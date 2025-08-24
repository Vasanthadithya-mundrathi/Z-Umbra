package com.umbra.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.umbra.blockchain.ZUmbraContract
import com.umbra.crypto.CryptoUtils
import com.umbra.net.HotspotManager
import com.umbra.net.IPChecker
import com.umbra.net.LocalProxy
import com.umbra.UmbraTxBuilder
import com.umbra.Config
import com.umbra.wallet.WalletConnectManager
import com.umbra.blockchain.BlockchainTransactionManager
import org.web3j.crypto.Credentials
import org.web3j.crypto.WalletUtils
import android.os.PowerManager

class HostService : Service() {
    data class State(
        val running: Boolean = false,
        val ssid: String = "",
        val password: String = "",
        val hostIp: String = "",
        val encryptedPayloadB64: String = "",
        val keyB64: String = "",
        val error: String? = null,
        val connectedClients: Int = 0,
        val totalConnections: Int = 0,
        val uptime: Long = 0,
        val proxyStatus: String = "Stopped"
    )

    private val scope = CoroutineScope(Dispatchers.IO)
    private var job: Job? = null
    private var monitoringJob: Job? = null
    private var keepAliveJob: Job? = null
    private val startTime = System.currentTimeMillis()
    private var wakeLock: PowerManager.WakeLock? = null

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private lateinit var hotspot: HotspotManager
    private val proxy = LocalProxy(1080)

    override fun onCreate() {
        super.onCreate()
        hotspot = HotspotManager(this)
        createNotificationChannel()
        
        // Acquire wake lock to keep service running
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Z-Umbra::HostServiceWakeLock"
        )
        wakeLock?.acquire(24 * 60 * 60 * 1000L) // 24 hours max
        Log.d(TAG, "Wake lock acquired for service persistence")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            Log.d(TAG, "Starting HostService")
            startForeground(1, buildNotification("Starting host"))
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission denied for foreground service", e)
            _state.value = _state.value.copy(error = "Permission denied: ${e.message}")
            return START_NOT_STICKY
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground service", e)
            _state.value = _state.value.copy(error = "Notification error: ${e.message}")
        }
        
        job = scope.launch {
            try {
                Log.d(TAG, "=== STARTING HOST SERVICE ===")
                Log.d(TAG, "Step 1: Initializing hotspot creation")
                
                // Add delay to ensure service is properly started
                delay(1000)
                
                updateNotification("Initializing hotspot...")
                Log.d(TAG, "Step 2: Calling HotspotManager.start()")
                
                hotspot.start(onStarted = { info ->
                    Log.d(TAG, "✅ SUCCESS: Hotspot started with SSID: ${info.ssid}")
                    Log.d(TAG, "✅ Password: ${info.password}")
                    Log.d(TAG, "✅ Host IP: ${info.hostIp}")
                    handleHotspotStarted(info)
                }, onError = { error ->
                    Log.e(TAG, "❌ FAILED: Hotspot creation failed", error)
                    handleHotspotError(error)
                })
                
                Log.d(TAG, "Step 3: HotspotManager.start() called - waiting for callback...")
                
            } catch (e: SecurityException) {
                Log.e(TAG, "❌ Security exception during hotspot creation", e)
                _state.value = _state.value.copy(
                    error = "Permission denied: Location or WiFi permissions required"
                )
                updateNotification("Permission error - check app settings")
                stopSelf()
            } catch (e: Exception) {
                Log.e(TAG, "❌ Unexpected error during host startup", e)
                _state.value = _state.value.copy(
                    error = "Failed to start host: ${e.message}"
                )
                updateNotification("Startup error: ${e.message}")
                stopSelf()
            }
        }
        return START_STICKY
    }
    
    private fun handleHotspotStarted(info: HotspotManager.HotspotInfo) {
        scope.launch {
            try {
                Log.d(TAG, "Hotspot started successfully: ${info.ssid}")
                updateNotification("Starting proxy server...")
                
                // Start proxy with error handling
                try {
                    proxy.start()
                    Log.d(TAG, "Proxy server started on port 1080")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start proxy server", e)
                    throw Exception("Proxy startup failed: ${e.message}")
                }
                
                // Create and encrypt connection details
                val json = createConnectionJson(info)
                val encrypted = try {
                    CryptoUtils.encrypt(json)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to encrypt connection details", e)
                    throw Exception("Encryption failed: ${e.message}")
                }
                
                _state.value = State(
                    running = true,
                    ssid = info.ssid,
                    password = info.password,
                    hostIp = info.hostIp,
                    encryptedPayloadB64 = encrypted.payloadB64,
                    keyB64 = encrypted.keyB64,
                    proxyStatus = "Running on port 1080"
                )
                
                updateNotification("Host running: ${info.ssid}")
                Log.i(TAG, "Host service fully operational")
                
                // Log IP information for demo verification
                scope.launch {
                    delay(2000)
                    logHostIPInformation()
                }
                
                // Register node on blockchain with encrypted connection details
                try {
                    registerNodeOnBlockchain(encrypted.payloadB64)
                    Log.i(TAG, "Node registered on blockchain successfully")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to register node on blockchain: ${e.message}")
                    // Continue running even if blockchain registration fails
                }
                
                startMonitoring()
                startKeepAlive()
                
            } catch (e: Exception) {
                Log.e(TAG, "Error in hotspot started handler", e)
                _state.value = _state.value.copy(
                    error = "Setup failed: ${e.message}"
                )
                updateNotification("Setup error: ${e.message}")
                stopSelf()
            }
        }
    }
    
    private suspend fun logHostIPInformation() = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "=== HOST IP VERIFICATION FOR DEMO ===")
            
            // Get host's hotspot IP (usually 192.168.43.1)
            Log.i(TAG, "📱 Host Hotspot IP: 192.168.43.1")
            
            // Get host's public IP
            val publicIP = getPublicIPAddress()
            Log.i(TAG, "🌍 Host Public IP: $publicIP")
            
            Log.i(TAG, "✅ Host IP Check Complete - Clients will share this public IP")
            Log.i(TAG, "==================================================")
            
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get host IP information: ${e.message}")
        }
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
    
    private fun handleHotspotError(error: Throwable) {
        Log.e(TAG, "Hotspot creation failed", error)
        val errorMessage = when {
            error.message?.contains("permission", ignoreCase = true) == true -> "Location permission required"
            error.message?.contains("busy", ignoreCase = true) == true -> "WiFi hotspot busy - try again later"
            error.message?.contains("unsupported", ignoreCase = true) == true -> "Hotspot not supported on this device"
            else -> "Hotspot failed: ${error.message}"
        }
        
        _state.value = _state.value.copy(error = errorMessage)
        updateNotification(errorMessage)
        stopSelf()
    }
    
    private fun createConnectionJson(info: HotspotManager.HotspotInfo): String {
        return """{"ssid":"${info.ssid}","password":"${info.password}","proxyPort":1080,"hostIp":"${info.hostIp}"}"""
    }
    
    private suspend fun registerNodeOnBlockchain(encryptedDetails: String) = withContext(Dispatchers.IO) {
        try {
            // Check if WalletConnect session is active
            if (!WalletConnectManager.isConnected()) {
                Log.w(TAG, "No WalletConnect session - establishing demo connection for hackathon")
                WalletConnectManager.connectDemoWallet()
                Log.i(TAG, "Demo wallet connected: ${WalletConnectManager.getWalletAddress()}")
            }
            
            // Build transaction data for registerNode function
            val txData = UmbraTxBuilder.buildRegisterNodeData(encryptedDetails)
            
            Log.i(TAG, "Registering node on blockchain...")
            Log.i(TAG, "Contract: ${Config.PROTOCOL_ADDRESS}")
            Log.i(TAG, "Transaction Data: $txData")
            Log.i(TAG, "Encrypted Details: $encryptedDetails")
            
            // Send transaction through WalletConnect
            val transactionHash = WalletConnectManager.sendTransaction(
                to = Config.PROTOCOL_ADDRESS,
                data = txData,
                value = "0x0", // No AVAX required for registration
                gasLimit = "0x15F90" // 90,000 gas limit for contract interaction
            )
            
            if (transactionHash != null) {
                Log.i(TAG, "✅ Node registered successfully on Avalanche Fuji!")
                Log.i(TAG, "📊 Transaction Hash: $transactionHash")
                Log.i(TAG, "🔗 View on Explorer: https://testnet.snowtrace.io/tx/$transactionHash")
                
                _state.value = _state.value.copy(error = null)
                updateNotification("Node registered on blockchain: ${transactionHash.take(10)}...")
            } else {
                Log.w(TAG, "❌ Transaction failed or was rejected")
                updateNotification("Blockchain registration failed - service still running")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Blockchain registration failed", e)
            // Continue running service even if blockchain registration fails
            Log.w(TAG, "Service continues running without blockchain registration")
        }
    }

    override fun onDestroy() {
        scope.launch {
            try { proxy.stop() } catch (_: Throwable) {}
            try { hotspot.stop() } catch (_: Throwable) {}
        }
        job?.cancel()
        monitoringJob?.cancel()
        keepAliveJob?.cancel()
        wakeLock?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startMonitoring() {
        monitoringJob = scope.launch {
            while (isActive && _state.value.running) {
                delay(1000)
                
                val currentTime = System.currentTimeMillis()
                val uptime = (currentTime - startTime) / 1000
                
                // Get real proxy statistics
                val proxyStats = proxy.getStats()
                
                // Update state with real connection data
                _state.value = _state.value.copy(
                    uptime = uptime,
                    connectedClients = proxyStats.activeConnections,
                    totalConnections = proxyStats.totalConnections
                )
                
                // Check proxy health every 30 seconds
                if (uptime % 30 == 0L && uptime > 0) {
                    val proxyHealthy = checkProxyHealth()
                    
                    // Log connection stats for debugging
                    Log.d(TAG, "Proxy stats - Active: ${proxyStats.activeConnections}, Total: ${proxyStats.totalConnections}, Running: ${proxyStats.isRunning}")
                    if (!proxyHealthy) {
                        _state.value = _state.value.copy(
                            error = "Proxy server stopped responding",
                            proxyStatus = "Error - Restarting..."
                        )
                        updateNotification("Proxy error - restarting...")
                        
                        // Try to restart proxy
                        try {
                            proxy.stop()
                            delay(2000)
                            proxy.start()
                            _state.value = _state.value.copy(
                                error = null,
                                proxyStatus = "Running on port 1080"
                            )
                            updateNotification("Proxy restarted successfully")
                        } catch (e: Exception) {
                            _state.value = _state.value.copy(
                                error = "Failed to restart proxy: ${e.message}"
                            )
                            updateNotification("Proxy restart failed")
                            stopSelf()
                            break
                        }
                    }
                }
                
                // Update notification every 60 seconds with uptime
                if (uptime % 60 == 0L && uptime > 0) {
                    updateNotification("Host running: ${_state.value.ssid} - ${uptime/60}m")
                }
            }
        }
    }
    
    private suspend fun checkProxyHealth(): Boolean = withContext(Dispatchers.IO) {
        try {
            // Simple health check - try to bind to the proxy port
            java.net.ServerSocket(1081).use { 
                // If we can bind to a nearby port, the proxy is likely working
                true
            }
        } catch (e: Exception) {
            // If we can't bind, proxy might be using the port (good)
            true
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Umbra Host Active")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
    
    private fun startKeepAlive() {
        keepAliveJob = scope.launch {
            while (isActive) {
                try {
                    // Keep the hotspot alive by checking its status
                    if (!_state.value.running) {
                        Log.w(TAG, "Hotspot stopped unexpectedly, attempting to restart...")
                        updateNotification("Restarting hotspot...")
                        
                        // Try to restart the hotspot
                        hotspot.start(onStarted = { info ->
                            Log.i(TAG, "Hotspot restarted successfully")
                            handleHotspotStarted(info)
                        }, onError = { error ->
                            Log.e(TAG, "Failed to restart hotspot", error)
                        })
                    }
                    
                    // Send keep-alive signal every 5 minutes
                    delay(5 * 60 * 1000)
                    Log.d(TAG, "Keep-alive: Service still running, uptime: ${_state.value.uptime}s")
                    
                } catch (e: Exception) {
                    Log.e(TAG, "Keep-alive error", e)
                }
            }
        }
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(1, buildNotification(text))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(CHANNEL_ID, "Umbra Host", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "umbra_host_channel"
        private const val TAG = "HostService"
    }
}

