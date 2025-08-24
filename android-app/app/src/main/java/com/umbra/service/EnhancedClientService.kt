package com.umbra.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.ProxyInfo
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.umbra.crypto.CryptoUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.GeneralSecurityException
import javax.crypto.BadPaddingException

/**
 * Enhanced ClientService with proper WiFi management, proxy testing, and connection monitoring
 */
class EnhancedClientService : Service() {
    companion object {
        private const val TAG = "EnhancedClientService"
        const val CHANNEL_ID = "umbra_enhanced_client_channel"
        const val EXTRA_KEY_B64 = "key_b64"
        const val EXTRA_PAYLOAD_B64 = "payload_b64"
    }

    data class State(
        val running: Boolean = false,
        val connecting: Boolean = false,
        val connected: Boolean = false,
        val connectionError: String? = null,
        val bytesRx: Long = 0,
        val bytesTx: Long = 0,
        val proxyStatus: String = "Disconnected",
        val hostSSID: String = "",
        val connectionTime: Long = 0
    )

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var connectionJob: Job? = null
    private var monitoringJob: Job? = null
    
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    
    private var connectionDetails: Details? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "EnhancedClientService created")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "EnhancedClientService starting...")
        
        try {
            startForeground(3, buildNotification("Initializing connection..."))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground service: ${e.message}", e)
            handleServiceError(e, "Failed to start service")
            return START_NOT_STICKY
        }
        
        connectionJob = scope.launch {
            try {
                val keyB64 = intent?.getStringExtra(EXTRA_KEY_B64)
                val payloadB64 = intent?.getStringExtra(EXTRA_PAYLOAD_B64)
                
                if (keyB64 == null || payloadB64 == null) {
                    Log.w(TAG, "Missing connection parameters: keyB64=${keyB64 != null}, payloadB64=${payloadB64 != null}")
                    handleConnectionError(IllegalArgumentException("Missing connection data"))
                    return@launch
                }
                
                _state.value = _state.value.copy(running = true, connecting = true)
                updateNotification("Decrypting connection details...")
                
                Log.d(TAG, "Decrypting connection details...")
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
                
                connectionDetails = parseJson(json)
                if (connectionDetails == null) {
                    Log.w(TAG, "Failed to parse connection details from JSON")
                    handleConnectionError(IllegalArgumentException("Invalid connection details format"))
                    return@launch
                }
                
                _state.value = _state.value.copy(hostSSID = connectionDetails!!.ssid)
                updateNotification("Connecting to WiFi: ${connectionDetails!!.ssid}")
                
                Log.d(TAG, "Connecting to WiFi: ${connectionDetails!!.ssid}")
                val success = connectToWiFi(connectionDetails!!)
                if (success) {
                    Log.d(TAG, "WiFi connection initiated, waiting for connection...")
                    delay(5000)
                    
                    Log.d(TAG, "Testing proxy connection...")
                    val proxyWorking = testProxyConnection(connectionDetails!!)
                    if (proxyWorking) {
                        Log.d(TAG, "Configuring system proxy settings...")
                        val proxyConfigured = configureSystemProxy(connectionDetails!!)
                        
                        // For complete anonymization, start VPN service if proxy config fails
                        var vpnStarted = false
                        if (!proxyConfigured) {
                            Log.d(TAG, "Starting VPN service for system-wide proxy routing...")
                            vpnStarted = startVpnService(connectionDetails!!)
                        }
                        
                        _state.value = _state.value.copy(
                            connecting = false,
                            connected = true,
                            proxyStatus = when {
                                proxyConfigured -> "Connected via SOCKS5 + System Proxy"
                                vpnStarted -> "Connected via SOCKS5 + VPN Tunnel"
                                else -> "Connected via SOCKS5 (Manual Config Required)"
                            },
                            connectionError = null
                        )
                        
                        val statusMessage = when {
                            proxyConfigured -> "Connected to ${connectionDetails!!.ssid} - All traffic routed through proxy"
                            vpnStarted -> "Connected to ${connectionDetails!!.ssid} - VPN tunnel active for anonymization"
                            else -> "Connected to ${connectionDetails!!.ssid} - Manual proxy config: ${connectionDetails!!.hostIp}:${connectionDetails!!.proxyPort}"
                        }
                        
                        updateNotification(statusMessage)
                        Log.i(TAG, "Successfully connected with proxy access (system proxy: $proxyConfigured, VPN: $vpnStarted)")
                        startConnectionMonitoring()
                    } else {
                        Log.w(TAG, "Proxy connection test failed")
                        handleConnectionError(Exception("Proxy connection failed - host may be offline"))
                    }
                } else {
                    Log.w(TAG, "WiFi connection failed")
                    handleConnectionError(Exception("WiFi connection failed - check credentials"))
                }
            } catch (e: SocketTimeoutException) {
                Log.e(TAG, "Connection timeout", e)
                handleConnectionError(e)
            } catch (e: SecurityException) {
                Log.e(TAG, "Permission denied for network operations", e)
                handlePermissionError(e)
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error during connection", e)
                handleConnectionError(e)
            }
        }
        
        return START_STICKY
    }

    override fun onDestroy() {
        Log.d(TAG, "EnhancedClientService stopping...")
        
        scope.launch {
            try {
                // Cleanup network callback
                networkCallback?.let {
                    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                    cm.unregisterNetworkCallback(it)
                    Log.d(TAG, "Network callback unregistered")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error during cleanup: ${e.message}")
            }
        }
        
        connectionJob?.cancel()
        monitoringJob?.cancel()
        scope.cancel()
        _state.value = State() // Reset state
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun connectToWiFi(details: Details): Boolean = withContext(Dispatchers.Main) {
        try {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            
            if (!wifi.isWifiEnabled) {
                Log.w(TAG, "WiFi is disabled, attempting to enable...")
                if (!wifi.setWifiEnabled(true)) {
                    throw IllegalStateException("Failed to enable WiFi")
                }
                delay(2000)
            }
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Log.d(TAG, "Using WifiNetworkSuggestion API for Android Q+")
                val suggestion = WifiNetworkSuggestion.Builder()
                    .setSsid(details.ssid)
                    .setWpa2Passphrase(details.password)
                    .setIsAppInteractionRequired(true)
                    .build()
                
                val result = wifi.addNetworkSuggestions(listOf(suggestion))
                
                // Register network callback to monitor connection
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val request = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build()
                
                networkCallback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        super.onAvailable(network)
                        Log.d(TAG, "Network available: $network")
                    }
                    
                    override fun onLost(network: Network) {
                        super.onLost(network)
                        Log.w(TAG, "Network lost: $network")
                        _state.value = _state.value.copy(
                            connected = false,
                            proxyStatus = "Connection lost"
                        )
                        updateNotification("Connection lost")
                    }
                    
                    override fun onUnavailable() {
                        super.onUnavailable()
                        Log.w(TAG, "Network unavailable")
                    }
                }
                
                cm.registerNetworkCallback(request, networkCallback!!)
                
                val success = result == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS
                if (success) {
                    Log.d(TAG, "Network suggestion added successfully")
                } else {
                    Log.w(TAG, "Failed to add network suggestion: $result")
                }
                return@withContext success
                
            } else {
                Log.d(TAG, "Using legacy WifiConfiguration API")
                @Suppress("DEPRECATION")
                val conf = WifiConfiguration().apply {
                    SSID = "\"${details.ssid}\""
                    preSharedKey = "\"${details.password}\""
                    allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                }
                
                @Suppress("DEPRECATION")
                val netId = wifi.addNetwork(conf)
                if (netId == -1) {
                    Log.w(TAG, "Failed to add WiFi network")
                    return@withContext false
                }
                
                @Suppress("DEPRECATION")
                val enableResult = wifi.enableNetwork(netId, true)
                @Suppress("DEPRECATION")
                wifi.reconnect()
                
                Log.d(TAG, "WiFi network configured and enabled: $enableResult")
                return@withContext enableResult
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission denied for WiFi operations", e)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "WiFi connection failed", e)
            throw e
        }
    }
    
    private suspend fun testProxyConnection(details: Details): Boolean = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Testing proxy connection to ${details.hostIp}:${details.proxyPort}")
            
            val socket = Socket()
            socket.connect(InetSocketAddress(details.hostIp, details.proxyPort), 8000)
            
            // Test SOCKS5 handshake
            val output = socket.getOutputStream()
            val input = socket.getInputStream()
            
            // Send SOCKS5 greeting
            output.write(byteArrayOf(0x05, 0x01, 0x00))
            output.flush()
            
            // Read response with timeout
            val response = ByteArray(2)
            val bytesRead = input.read(response)
            
            socket.close()
            
            // Check if we got valid SOCKS5 response
            val isValid = bytesRead == 2 && response[0] == 0x05.toByte() && response[1] == 0x00.toByte()
            Log.d(TAG, "Proxy test result: $isValid (bytes read: $bytesRead)")
            return@withContext isValid
        } catch (e: SocketTimeoutException) {
            Log.w(TAG, "Proxy connection timeout", e)
            false
        } catch (e: Exception) {
            Log.w(TAG, "Proxy connection failed: ${e.message}", e)
            false
        }
    }
    
    private suspend fun configureSystemProxy(details: Details): Boolean = withContext(Dispatchers.Main) {
        try {
            Log.d(TAG, "Attempting to configure system proxy: ${details.hostIp}:${details.proxyPort}")
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // For Android Q+, we need to configure proxy through WiFi network suggestion
                val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                
                // Create proxy info for SOCKS5 proxy
                val proxyInfo = ProxyInfo.buildDirectProxy(details.hostIp, details.proxyPort)
                
                // Create new network suggestion with proxy configuration
                val suggestionWithProxy = WifiNetworkSuggestion.Builder()
                    .setSsid(details.ssid)
                    .setWpa2Passphrase(details.password)
                    .setIsAppInteractionRequired(true)
                    .build()
                    
                // Note: Android Q+ doesn't allow apps to set system-wide proxy directly
                // This requires user to manually configure proxy in WiFi settings
                Log.i(TAG, "Proxy configuration: Manual setup required in WiFi settings")
                Log.i(TAG, "Proxy details: HTTP/SOCKS - ${details.hostIp}:${details.proxyPort}")
                
                return@withContext false // Manual configuration required
                
            } else {
                // For older Android versions, try to configure proxy through WifiConfiguration
                try {
                    val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                    
                    // Get current network configuration
                    @Suppress("DEPRECATION")
                    val configuredNetworks = wifi.configuredNetworks
                    
                    configuredNetworks?.forEach { config ->
                        if (config.SSID == "\"${details.ssid}\"") {
                            // Use reflection to set proxy (undocumented API)
                            try {
                                val proxyInfo = ProxyInfo.buildDirectProxy(details.hostIp, details.proxyPort)
                                val httpProxyField = WifiConfiguration::class.java.getDeclaredField("httpProxy")
                                httpProxyField.isAccessible = true
                                httpProxyField.set(config, proxyInfo)
                                
                                @Suppress("DEPRECATION")
                                val result = wifi.updateNetwork(config)
                                
                                if (result >= 0) {
                                    Log.i(TAG, "Proxy configuration applied successfully")
                                    return@withContext true
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Reflection-based proxy configuration failed: ${e.message}")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Legacy proxy configuration failed: ${e.message}")
                }
                
                return@withContext false
            }
        } catch (e: Exception) {
            Log.e(TAG, "System proxy configuration failed: ${e.message}", e)
            return@withContext false
        }
    }
    
    private suspend fun startVpnService(details: Details): Boolean = withContext(Dispatchers.Main) {
        try {
            Log.d(TAG, "Starting VPN service for proxy routing: ${details.hostIp}:${details.proxyPort}")
            
            // Create VPN service intent
            val vpnIntent = Intent(applicationContext, ProxyVpnService::class.java).apply {
                putExtra(ProxyVpnService.EXTRA_PROXY_HOST, details.hostIp)
                putExtra(ProxyVpnService.EXTRA_PROXY_PORT, details.proxyPort)
            }
            
            // Check if VPN permission is available
            val vpnServiceIntent = android.net.VpnService.prepare(applicationContext)
            if (vpnServiceIntent != null) {
                Log.w(TAG, "VPN permission not granted - user interaction required")
                // In a real app, this would trigger a user permission request
                return@withContext false
            }
            
            // Start VPN service
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                applicationContext.startForegroundService(vpnIntent)
            } else {
                applicationContext.startService(vpnIntent)
            }
            
            Log.i(TAG, "VPN service started for system-wide proxy routing")
            return@withContext true
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start VPN service: ${e.message}", e)
            return@withContext false
        }
    }
    
    private fun startConnectionMonitoring() {
        monitoringJob = scope.launch {
            val startTime = System.currentTimeMillis()
            var lastProxyCheck = 0L
            
            while (isActive && _state.value.connected) {
                delay(1000)
                
                val currentTime = System.currentTimeMillis()
                val connectionTime = (currentTime - startTime) / 1000
                
                // Test proxy connection every 30 seconds
                if (currentTime - lastProxyCheck > 30000) {
                    val proxyWorking = connectionDetails?.let { 
                        try {
                            testProxyConnection(it)
                        } catch (e: Exception) {
                            Log.w(TAG, "Proxy check failed: ${e.message}")
                            false
                        }
                    } ?: false
                    lastProxyCheck = currentTime
                    
                    if (!proxyWorking) {
                        Log.w(TAG, "Proxy connection lost during monitoring")
                        _state.value = _state.value.copy(
                            connected = false,
                            proxyStatus = "Proxy connection lost",
                            connectionError = "Host proxy is unreachable"
                        )
                        updateNotification("Connection lost - proxy unreachable")
                        break
                    }
                }
                
                _state.value = _state.value.copy(
                    connectionTime = connectionTime,
                    proxyStatus = "Connected - ${connectionTime}s"
                )
                
                // Update notification every 60 seconds
                if (connectionTime % 60 == 0L && connectionTime > 0) {
                    updateNotification("Connected to ${connectionDetails?.ssid} - ${connectionTime/60}m")
                }
            }
        }
    }
    
    private data class Details(
        val ssid: String, 
        val password: String, 
        val hostIp: String, 
        val proxyPort: Int
    )

    private fun parseJson(json: String): Details? {
        fun get(key: String): String? {
            val pattern = Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"")
            return pattern.find(json)?.groups?.get(1)?.value
        }
        fun getInt(key: String): Int? {
            val pattern = Regex("\"$key\"\\s*:\\s*([0-9]+)")
            return pattern.find(json)?.groups?.get(1)?.value?.toIntOrNull()
        }
        val ssid = get("ssid") ?: return null
        val password = get("password") ?: return null
        val hostIp = get("hostIp") ?: "192.168.43.1"
        val proxyPort = getInt("proxyPort") ?: 1080
        return Details(ssid, password, hostIp, proxyPort)
    }

    private fun handleServiceError(error: Throwable, message: String) {
        Log.e(TAG, "Service error: $message", error)
        _state.value = _state.value.copy(
            connecting = false,
            connected = false,
            connectionError = message,
            running = false
        )
        updateNotification("Error: $message")
    }

    private suspend fun handleConnectionError(error: Throwable) {
        val message = when (error) {
            is SocketTimeoutException -> "Connection timeout - host may be unreachable"
            is SecurityException -> "Permission denied - please grant network permissions"
            is IllegalArgumentException -> "Invalid connection data"
            is IllegalStateException -> error.message ?: "Connection failed"
            else -> "Connection failed: ${error.message}"
        }
        
        Log.e(TAG, "Connection error: $message", error)
        _state.value = _state.value.copy(
            connecting = false,
            connected = false,
            connectionError = message,
            running = false
        )
        updateNotification("Error: $message")
        delay(5000)
        stopSelf()
    }

    private suspend fun handleDecryptionError(error: Throwable) {
        val message = "Invalid encryption key or corrupted data"
        Log.e(TAG, "Decryption error: $message", error)
        _state.value = _state.value.copy(
            connecting = false,
            connected = false,
            connectionError = message,
            running = false
        )
        updateNotification("Error: $message")
        delay(3000)
        stopSelf()
    }

    private suspend fun handlePermissionError(error: Throwable) {
        val message = "Network permissions required"
        Log.e(TAG, "Permission error: $message", error)
        _state.value = _state.value.copy(
            connecting = false,
            connected = false,
            connectionError = message,
            running = false
        )
        updateNotification("Error: $message")
        delay(3000)
        stopSelf()
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Umbra Client (Enhanced)")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        try {
            val notification = buildNotification(text)
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(3, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update notification: ${e.message}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Umbra Enhanced Client Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows connection status for Umbra enhanced client"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
}