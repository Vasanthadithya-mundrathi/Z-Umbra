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
import kotlinx.coroutines.flow.asStateFlow
import java.net.SocketTimeoutException
import java.net.ConnectException
import java.io.IOException

/**
 * BlockchainMonitorService - Background service for real-time blockchain monitoring
 * Continuously monitors for new node registrations and blockchain events
 */
class BlockchainMonitorService : Service() {
    
    companion object {
        private const val TAG = "BlockchainMonitorService"
        const val CHANNEL_ID = "umbra_blockchain_monitor_channel"
        
        /**
         * Helper function to start the monitoring service
         */
        fun start(context: Context) {
            val intent = Intent(context, BlockchainMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
        
        /**
         * Helper function to stop the monitoring service
         */
        fun stop(context: Context) {
            val intent = Intent(context, BlockchainMonitorService::class.java)
            context.stopService(intent)
        }
    }
    
    data class MonitoringState(
        val isActive: Boolean = false,
        val lastBlockNumber: Long = 0,
        val totalNodesFound: Int = 0,
        val connectionStatus: String = "Disconnected",
        val error: String? = null,
        val retryCount: Int = 0,
        val lastSyncTime: Long = 0
    )
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var monitoringJob: Job? = null
    private var syncJob: Job? = null
    private var retryCount = 0
    private val maxRetries = 5
    
    private val _state = MutableStateFlow(MonitoringState())
    val state: StateFlow<MonitoringState> = _state.asStateFlow()
    
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "BlockchainMonitorService created")
        createNotificationChannel()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "BlockchainMonitorService starting...")
        
        try {
            startForeground(4, buildNotification("Starting blockchain monitoring..."))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground service: ${e.message}", e)
            handleServiceError(e, "Failed to start monitoring service")
            return START_NOT_STICKY
        }
        
        startMonitoring()
        return START_STICKY
    }
    
    private fun startMonitoring() {
        monitoringJob?.cancel()
        monitoringJob = scope.launch {
            try {
                Log.d(TAG, "Initializing blockchain monitoring...")
                _state.value = _state.value.copy(
                    isActive = true,
                    connectionStatus = "Connecting to blockchain...",
                    retryCount = retryCount
                )
                updateNotification("Connecting to Avalanche Fuji...")
                
                // Check blockchain connection health with timeout
                val isHealthy = withTimeout(30000) {
                    try {
                        NetworkDiscovery.isConnectionHealthy()
                    } catch (e: Exception) {
                        Log.e(TAG, "Health check failed: ${e.message}", e)
                        false
                    }
                }
                
                if (!isHealthy) {
                    throw ConnectException("Cannot connect to Avalanche Fuji testnet - network may be down")
                }
                
                Log.d(TAG, "Blockchain connection healthy, fetching latest block...")
                val latestBlock = try {
                    NetworkDiscovery.getLatestBlockNumber()
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to get latest block, using 0: ${e.message}")
                    0L
                }
                
                _state.value = _state.value.copy(
                    lastBlockNumber = latestBlock,
                    connectionStatus = "Connected",
                    error = null,
                    lastSyncTime = System.currentTimeMillis()
                )
                updateNotification("Connected to blockchain - monitoring for nodes")
                Log.i(TAG, "Successfully connected to blockchain at block $latestBlock")
                
                // Reset retry count on successful connection
                retryCount = 0
                
                // Start real-time event monitoring
                try {
                    NetworkDiscovery.startEventMonitoring()
                    Log.d(TAG, "Event monitoring started")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to start event monitoring: ${e.message}", e)
                    // Continue without event monitoring
                }
                
                // Start periodic sync
                startPeriodicSync()
                
                // Monitor new nodes and update state
                try {
                    NetworkDiscovery.newNodeFlow.collect { newNode ->
                        Log.d(TAG, "New node discovered: ${newNode.host}")
                        _state.value = _state.value.copy(
                            totalNodesFound = _state.value.totalNodesFound + 1
                        )
                        updateNotification("Monitoring active - ${_state.value.totalNodesFound} nodes found")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Node flow collection failed: ${e.message}", e)
                    // Continue monitoring without node flow
                }
                
            } catch (e: SocketTimeoutException) {
                Log.e(TAG, "Blockchain connection timeout", e)
                handleBlockchainError(e, "Connection timeout")
            } catch (e: ConnectException) {
                Log.e(TAG, "Cannot connect to blockchain", e)
                handleBlockchainError(e, "Cannot connect to blockchain")
            } catch (e: IOException) {
                Log.e(TAG, "Network I/O error", e)
                handleBlockchainError(e, "Network error")
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected monitoring error", e)
                handleBlockchainError(e, "Monitoring error")
            }
        }
    }
    
    override fun onDestroy() {
        Log.d(TAG, "BlockchainMonitorService stopping...")
        monitoringJob?.cancel()
        syncJob?.cancel()
        scope.cancel()
        _state.value = MonitoringState() // Reset state
        super.onDestroy()
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    private fun handleBlockchainError(error: Throwable, context: String) {
        retryCount++
        
        val message = when (error) {
            is SocketTimeoutException -> "Blockchain connection timeout"
            is ConnectException -> "Cannot reach blockchain network"
            is IOException -> "Network connection error"
            else -> "$context: ${error.message}"
        }
        
        Log.e(TAG, "Blockchain error (retry $retryCount/$maxRetries): $message", error)
        
        _state.value = _state.value.copy(
            isActive = false,
            connectionStatus = "Error",
            error = message,
            retryCount = retryCount
        )
        updateNotification("Error: $message")
        
        if (retryCount < maxRetries) {
            val delayMs = (retryCount * 30000L).coerceAtMost(300000L) // Max 5 minutes
            Log.d(TAG, "Retrying in ${delayMs/1000} seconds...")
            
            scope.launch {
                delay(delayMs)
                if (isActive) {
                    Log.d(TAG, "Attempting to restart monitoring (retry $retryCount)")
                    startMonitoring()
                }
            }
        } else {
            Log.e(TAG, "Max retries exceeded, stopping service")
            updateNotification("Monitoring failed after $maxRetries attempts")
            stopSelf()
        }
    }
    
    private fun handleServiceError(error: Throwable, message: String) {
        Log.e(TAG, "Service error: $message", error)
        _state.value = _state.value.copy(
            isActive = false,
            connectionStatus = "Service Error",
            error = message
        )
        updateNotification("Error: $message")
    }
    
    /**
     * Performs periodic health checks and synchronization
     */
    private fun startPeriodicSync() {
        syncJob?.cancel()
        syncJob = scope.launch {
            while (isActive && _state.value.isActive) {
                try {
                    delay(60000) // Check every minute
                    
                    Log.d(TAG, "Performing periodic sync...")
                    val currentTime = System.currentTimeMillis()
                    
                    // Check if connection is still healthy
                    val isHealthy = try {
                        withTimeout(10000) {
                            NetworkDiscovery.isConnectionHealthy()
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Health check failed during sync: ${e.message}")
                        false
                    }
                    
                    if (!isHealthy) {
                        throw ConnectException("Connection health check failed")
                    }
                    
                    // Get current block number
                    val currentBlock = try {
                        NetworkDiscovery.getLatestBlockNumber()
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to get block number during sync: ${e.message}")
                        _state.value.lastBlockNumber // Keep previous value
                    }
                    
                    // Fetch recent nodes to keep cache updated
                    val recentNodes = try {
                        NetworkDiscovery.fetchRecentNodes()
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to fetch recent nodes: ${e.message}")
                        emptyList()
                    }
                    
                    _state.value = _state.value.copy(
                        lastBlockNumber = currentBlock,
                        totalNodesFound = recentNodes.size,
                        lastSyncTime = currentTime,
                        error = null // Clear error on successful sync
                    )
                    
                    val minutes = (currentTime - _state.value.lastSyncTime) / 60000
                    updateNotification("Monitoring active - ${recentNodes.size} nodes, block $currentBlock")
                    
                    Log.d(TAG, "Sync completed - ${recentNodes.size} nodes, block $currentBlock")
                    
                } catch (e: SocketTimeoutException) {
                    Log.w(TAG, "Sync timeout", e)
                    handleSyncError(e, "Sync timeout")
                } catch (e: ConnectException) {
                    Log.w(TAG, "Connection lost during sync", e)
                    handleSyncError(e, "Connection lost")
                } catch (e: Exception) {
                    Log.w(TAG, "Sync error", e)
                    handleSyncError(e, "Sync failed")
                }
            }
            Log.d(TAG, "Periodic sync stopped")
        }
    }
    
    private fun handleSyncError(error: Throwable, context: String) {
        val message = "$context: ${error.message}"
        Log.w(TAG, "Sync error: $message")
        
        _state.value = _state.value.copy(
            error = message
        )
        
        // Don't restart on sync errors, just log and continue
        // Let the main monitoring loop handle reconnection
    }
    
    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Umbra Blockchain Monitor")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
    
    private fun updateNotification(text: String) {
        try {
            val notification = buildNotification(text)
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(4, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update notification: ${e.message}")
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, 
                "Blockchain Monitoring", 
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Real-time blockchain event monitoring for Umbra network"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
}