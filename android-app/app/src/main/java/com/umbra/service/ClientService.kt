package com.umbra.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.MacAddress
import android.net.ProxyInfo
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.umbra.crypto.CryptoUtils
import com.umbra.wallet.WalletConnectManager
import com.umbra.blockchain.BlockchainTransactionManager
import com.umbra.UmbraTxBuilder
import com.umbra.Config
import android.os.PowerManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.net.SocketTimeoutException
import java.security.GeneralSecurityException
import javax.crypto.BadPaddingException
import java.math.BigInteger

class ClientService : Service() {
    companion object {
        private const val TAG = "ClientService"
        const val EXTRA_KEY_B64 = "key_b64"
        const val EXTRA_PAYLOAD_B64 = "payload_b64"
        private const val CHANNEL_ID = "client_service"
    }

    data class State(
        val running: Boolean = false,
        val connected: Boolean = false,
        val bytesRx: Long = 0,
        val bytesTx: Long = 0,
        val errorMessage: String? = null,
        val hostAddress: String? = null,
        val totalPaidWei: BigInteger = BigInteger.ZERO,
        val connectionStartTime: Long = 0L,
        val lastPaymentTx: String? = null
    )

    private val scope = CoroutineScope(Dispatchers.IO)
    private var job: Job? = null
    private var paymentJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        
        // Acquire wake lock to keep service running
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Z-Umbra::ClientServiceWakeLock"
        )
        wakeLock?.acquire(4 * 60 * 60 * 1000L) // 4 hours max
        Log.d(TAG, "Wake lock acquired for client service persistence")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "=== CLIENT SERVICE STARTING ===")
        Log.d(TAG, "Step 1: Starting foreground service...")
        
        try {
            startForeground(2, buildNotification("Connecting"))
            Log.d(TAG, "✅ Foreground service started")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to start foreground service: ${e.message}", e)
            handleServiceError(e, "Failed to start service")
            return START_NOT_STICKY
        }
        
        job = scope.launch {
            try {
                Log.d(TAG, "Step 2: Processing intent parameters...")
                
                val payloadB64 = intent?.getStringExtra(EXTRA_PAYLOAD_B64)
                val useBlockchainData = intent?.getBooleanExtra("use_blockchain_data", false) ?: false
                val hostAddress = intent?.getStringExtra("host_address")
                
                Log.d(TAG, "Parameters received:")
                Log.d(TAG, "  payloadB64: ${if (payloadB64 != null) "[${payloadB64.length} chars]" else "null"}")
                Log.d(TAG, "  useBlockchainData: $useBlockchainData")
                Log.d(TAG, "  hostAddress: $hostAddress")
                
                if (payloadB64 == null || hostAddress == null) {
                    Log.e(TAG, "❌ Missing connection parameters")
                    handleConnectionError(IllegalArgumentException("Missing connection data"))
                    return@launch
                }
                
                Log.d(TAG, "Step 3: Processing connection to host: $hostAddress")
                updateNotification("Processing blockchain connection...")
                
                if (useBlockchainData) {
                    Log.d(TAG, "Step 4: Using blockchain data path - DEMO MODE")
                    
                    // DEMO: Decode the base64 payload directly (it's not encrypted for demo)
                    val decodedBytes = try {
                        java.util.Base64.getDecoder().decode(payloadB64)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to decode demo payload", e)
                        handleConnectionError(IllegalArgumentException("Invalid demo payload"))
                        return@launch
                    }
                    
                    val json = String(decodedBytes)
                    Log.d(TAG, "Decoded connection JSON: $json")
                    
                    val details = parseJson(json)
                    if (details != null) {
                        Log.d(TAG, "Step 5: Parsed connection details:")
                        Log.d(TAG, "  SSID: ${details.ssid}")
                        Log.d(TAG, "  Password: ${details.password}")
                        Log.d(TAG, "  Host IP: ${details.hostIp}")
                        
                        updateNotification("Connecting to WiFi: ${details.ssid}")
                        
                        Log.d(TAG, "Step 6: Attempting WiFi connection to REAL hotspot...")
                        connectWifi(details)
                        
                        // Wait a bit for connection to establish
                        delay(3000)
                        
                        _state.value = _state.value.copy(
                            running = true, 
                            connected = true, 
                            errorMessage = null,
                            hostAddress = hostAddress,
                            connectionStartTime = System.currentTimeMillis()
                        )
                        updateNotification("Connected to ${details.ssid} - Checking IP...")
                        
                        // Log IP information for demo verification
                        delay(2000)
                        logIPInformation()
                        
                        // Initiate blockchain payment escrow
                        initiateBlockchainPayment(hostAddress)
                        
                        // Start payment streaming (every minute)
                        startPaymentStreaming(hostAddress)
                        
                        updateNotification("Connected - Traffic routing through host")
                        Log.i(TAG, "✅ Successfully connected to REAL hotspot: ${details.ssid}")
                    } else {
                        Log.w(TAG, "Failed to parse demo connection details")
                        handleConnectionError(IllegalArgumentException("Invalid demo connection format"))
                    }
                } else {
                    // Legacy path with provided key
                    val keyB64 = intent?.getStringExtra(EXTRA_KEY_B64)
                    if (keyB64 == null) {
                        Log.w(TAG, "Missing decryption key for legacy connection")
                        handleConnectionError(IllegalArgumentException("Missing decryption key"))
                        return@launch
                    }
                    
                    Log.d(TAG, "Decrypting connection details...")
                    updateNotification("Decrypting connection details...")
                    
                    val json = try {
                        CryptoUtils.decrypt(keyB64, payloadB64)
                    } catch (e: GeneralSecurityException) {
                        Log.e(TAG, "Decryption failed - invalid key or corrupted data", e)
                        handleDecryptionError(e)
                        return@launch
                    } catch (e: BadPaddingException) {
                        Log.e(TAG, "Decryption failed - authentication error", e)
                        handleDecryptionError(e)
                        return@launch
                    }
                    
                    Log.d(TAG, "Parsing connection details...")
                    val details = parseJson(json)
                    if (details != null) {
                        Log.d(TAG, "Connecting to WiFi: ${details.ssid}")
                        updateNotification("Connecting to WiFi: ${details.ssid}")
                        connectWifi(details)
                        
                        _state.value = _state.value.copy(running = true, connected = true, errorMessage = null)
                        updateNotification("Connected to ${details.ssid}")
                        Log.i(TAG, "Successfully connected to ${details.ssid}")
                    } else {
                        Log.w(TAG, "Failed to parse connection details from JSON")
                        handleConnectionError(IllegalArgumentException("Invalid connection details format"))
                    }
                }
            } catch (e: SocketTimeoutException) {
                Log.e(TAG, "Connection timeout", e)
                handleConnectionError(e)
            } catch (e: SecurityException) {
                Log.e(TAG, "Permission denied for WiFi operations", e)
                handlePermissionError(e)
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error during connection", e)
                handleConnectionError(e)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        Log.d(TAG, "ClientService stopping...")
        job?.cancel()
        paymentJob?.cancel()
        wakeLock?.release()
        _state.value = State() // Reset state
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun connectWifi(d: Details) {
        try {
            Log.d(TAG, "=== STARTING WIFI CONNECTION ===")
            Log.d(TAG, "Target SSID: ${d.ssid}")
            Log.d(TAG, "Target Password: ${d.password.take(4)}...")
            
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            
            Log.d(TAG, "WiFi enabled: ${wifi.isWifiEnabled}")
            
            if (!wifi.isWifiEnabled) {
                Log.w(TAG, "WiFi is disabled, attempting to enable...")
                @Suppress("DEPRECATION")
                if (!wifi.setWifiEnabled(true)) {
                    throw IllegalStateException("Failed to enable WiFi")
                }
                Log.d(TAG, "WiFi enable requested - waiting...")
                // Wait for WiFi to enable
                delay(2000)
                Log.d(TAG, "WiFi enabled: ${wifi.isWifiEnabled}")
            }
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Log.d(TAG, "Using WifiNetworkSuggestion API for Android Q+")
                val suggestion = WifiNetworkSuggestion.Builder()
                    .setSsid(d.ssid)
                    .setWpa2Passphrase(d.password)
                    .setIsAppInteractionRequired(true)
                    .build()
                    
                Log.d(TAG, "Adding network suggestion...")
                val result = wifi.addNetworkSuggestions(listOf(suggestion))
                
                Log.d(TAG, "Network suggestion result: $result")
                
                if (result != WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
                    throw IllegalStateException("Failed to add network suggestion: $result")
                }
                Log.d(TAG, "✅ Network suggestion added successfully")
            } else {
                Log.d(TAG, "Using legacy WifiConfiguration API")
                @Suppress("DEPRECATION")
                val conf = WifiConfiguration().apply {
                    SSID = "\"${d.ssid}\""
                    preSharedKey = "\"${d.password}\""
                    allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                }
                @Suppress("DEPRECATION")
                val netId = wifi.addNetwork(conf)
                Log.d(TAG, "Network added with ID: $netId")
                
                if (netId == -1) {
                    throw IllegalStateException("Failed to add WiFi network")
                }
                @Suppress("DEPRECATION")
                val enabled = wifi.enableNetwork(netId, true)
                Log.d(TAG, "Network enabled: $enabled")
                
                if (!enabled) {
                    throw IllegalStateException("Failed to enable WiFi network")
                }
                Log.d(TAG, "✅ WiFi network configured and enabled")
            }
            
            Log.d(TAG, "✅ WiFi connection process completed")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ WiFi connection failed", e)
            throw e
        }
    }

    private suspend fun logIPInformation() {
        try {
            Log.i(TAG, "=== IP VERIFICATION FOR DEMO ===")
            
            // Get local IP on the hotspot network
            val localIP = getLocalIPAddress()
            Log.i(TAG, "📱 Client Local IP: $localIP")
            
            // Get public IP (should be same as host's public IP)
            val publicIP = getPublicIPAddress()
            Log.i(TAG, "🌍 Client Public IP: $publicIP")
            
            Log.i(TAG, "✅ IP Check Complete - Client should show same public IP as host")
            Log.i(TAG, "================================================")
            
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get IP information: ${e.message}")
        }
    }
    
    private fun getLocalIPAddress(): String {
        try {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
            for (networkInterface in interfaces) {
                val addresses = networkInterface.inetAddresses
                for (address in addresses) {
                    if (!address.isLoopbackAddress && address is java.net.Inet4Address) {
                        val ip = address.hostAddress
                        if (ip?.startsWith("192.168.43.") == true) {
                            return ip
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get local IP: ${e.message}")
        }
        return "Unknown"
    }
    
    private suspend fun getPublicIPAddress(): String = withContext(Dispatchers.IO) {
        try {
            val url = java.net.URL("https://api.ipify.org")
            val connection = url.openConnection()
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            val response = connection.getInputStream().bufferedReader().readText()
            response.trim()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get public IP: ${e.message}")
            "Unknown"
        }
    }
    
    private data class Details(val ssid: String, val password: String, val hostIp: String, val proxyPort: Int)
    
    private fun createTestConnectionJson(): String {
        // Production: No test data allowed - proper decryption required
        throw IllegalStateException("Test connection data not available in production build")
    }

    private fun parseJson(json: String): Details? {
        // Minimal parsing without dependencies; expects fixed keys
        fun get(key: String): String? {
            val pattern = Regex("""\"$key\"\s*:\s*\"([^\"]+)\"""
            )
            return pattern.find(json)?.groups?.get(1)?.value
        }
        fun getInt(key: String): Int? {
            val pattern = Regex("""\"$key\"\s*:\s*([0-9]+)""")
            return pattern.find(json)?.groups?.get(1)?.value?.toIntOrNull()
        }
        val ssid = get("ssid") ?: return null
        val password = get("password") ?: return null
        val hostIp = get("hostIp") ?: "192.168.43.1"
        val proxyPort = getInt("proxyPort") ?: 1080
        return Details(ssid, password, hostIp, proxyPort)
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Umbra Client")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    private fun handleServiceError(error: Throwable, message: String) {
        Log.e(TAG, "Service error: $message", error)
        _state.value = _state.value.copy(errorMessage = message, running = false, connected = false)
        updateNotification("Error: $message")
    }

    private suspend fun handleConnectionError(error: Throwable) {
        val message = when (error) {
            is SocketTimeoutException -> "Connection timeout - host may be unreachable"
            is SecurityException -> "Permission denied - please grant WiFi permissions"
            is IllegalArgumentException -> "Invalid connection data"
            is IllegalStateException -> error.message ?: "Connection failed"
            else -> "Connection failed: ${error.message}"
        }
        
        Log.e(TAG, "Connection error: $message", error)
        _state.value = _state.value.copy(errorMessage = message, running = false, connected = false)
        updateNotification("Error: $message")
        delay(5000)
        stopSelf()
    }

    private suspend fun handleDecryptionError(error: Throwable) {
        val message = "Invalid encryption key or corrupted data"
        Log.e(TAG, "Decryption error: $message", error)
        _state.value = _state.value.copy(errorMessage = message, running = false, connected = false)
        updateNotification("Error: $message")
        delay(3000)
        stopSelf()
    }

    private suspend fun handlePermissionError(error: Throwable) {
        val message = "WiFi permissions required"
        Log.e(TAG, "Permission error: $message", error)
        _state.value = _state.value.copy(errorMessage = message, running = false, connected = false)
        updateNotification("Error: $message")
        delay(3000)
        stopSelf()
    }

    private fun updateNotification(text: String) {
        try {
            val notification = buildNotification(text)
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(2, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update notification: ${e.message}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Umbra Client Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows connection status for Umbra client"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
    
    private suspend fun initiateBlockchainPayment(hostAddress: String) = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "=== INITIATING REAL BLOCKCHAIN PAYMENT ===")
            Log.i(TAG, "Host address: $hostAddress")
            
            // Calculate escrow amount (0.001 AVAX for demo)
            val escrowAmount = BigInteger.valueOf(1000000000000000L) // 0.001 AVAX
            
            // Send REAL blockchain transaction that will appear on Snowtrace
            val txHash = BlockchainTransactionManager.sendPaymentEscrow(
                hostAddress = hostAddress,
                amount = escrowAmount
            )
            
            if (txHash != null) {
                Log.i(TAG, "✅ Payment escrow successful!")
                Log.i(TAG, "Transaction: $txHash")
                Log.i(TAG, "View on Snowtrace: https://testnet.snowtrace.io/tx/$txHash")
                
                _state.value = _state.value.copy(
                    totalPaidWei = escrowAmount,
                    lastPaymentTx = txHash
                )
                
                val escrowAvax = escrowAmount.toDouble() / 1e18
                updateNotification("Payment escrowed: ${escrowAvax} AVAX")
            } else {
                Log.w(TAG, "Payment escrow failed or was rejected")
                updateNotification("Payment failed - continuing without blockchain")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initiate blockchain payment", e)
            // Continue without blockchain payment
        }
    }
    
    private fun startPaymentStreaming(hostAddress: String) {
        paymentJob = scope.launch {
            Log.i(TAG, "Starting REAL payment streaming for host: $hostAddress")
            
            // Wait initial period before first payment
            delay(60000) // 1 minute
            
            while (_state.value.connected) {
                try {
                    // Process additional payment every minute
                    val additionalPayment = BigInteger.valueOf(1000000000000000L) // 0.001 AVAX
                    
                    Log.i(TAG, "Sending REAL streaming payment: ${additionalPayment.toDouble() / 1e18} AVAX")
                    
                    // Send REAL blockchain transaction
                    val txHash = BlockchainTransactionManager.sendPaymentEscrow(
                        hostAddress = hostAddress,
                        amount = additionalPayment
                    )
                    
                    if (txHash != null) {
                        val newTotal = _state.value.totalPaidWei.add(additionalPayment)
                        _state.value = _state.value.copy(
                            totalPaidWei = newTotal,
                            lastPaymentTx = txHash
                        )
                        
                        val totalAvax = newTotal.toDouble() / 1e18
                        Log.i(TAG, "✅ Streaming payment sent. Total paid: $totalAvax AVAX")
                        updateNotification("Connected - Total paid: ${String.format("%.4f", totalAvax)} AVAX")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Streaming payment failed: ${e.message}")
                }
                
                // Wait for next payment interval
                delay(60000) // 1 minute
            }
            
            Log.i(TAG, "Payment streaming stopped - connection ended")
        }
    }
}

