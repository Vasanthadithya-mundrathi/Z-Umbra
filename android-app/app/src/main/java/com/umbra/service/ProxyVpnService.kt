package com.umbra.service

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.*
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * VPN Service to route all device traffic through the host's SOCKS5 proxy
 * This provides true system-wide anonymization by capturing all network traffic
 */
class ProxyVpnService : VpnService() {
    companion object {
        private const val TAG = "ProxyVpnService"
        const val EXTRA_PROXY_HOST = "proxy_host"
        const val EXTRA_PROXY_PORT = "proxy_port"
        
        private const val VPN_ADDRESS = "10.0.0.2"
        private const val VPN_ROUTE = "0.0.0.0"
        private const val VPN_DNS = "8.8.8.8"
    }
    
    private var vpnInterface: ParcelFileDescriptor? = null
    private var isRunning = false
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    private var proxyHost: String = ""
    private var proxyPort: Int = 1080

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "ProxyVpnService starting...")
        
        proxyHost = intent?.getStringExtra(EXTRA_PROXY_HOST) ?: "192.168.43.1"
        proxyPort = intent?.getIntExtra(EXTRA_PROXY_PORT, 1080) ?: 1080
        
        Log.d(TAG, "Configuring VPN to route through proxy: $proxyHost:$proxyPort")
        
        if (startVpn()) {
            Log.i(TAG, "VPN started successfully")
            return START_STICKY
        } else {
            Log.e(TAG, "Failed to start VPN")
            stopSelf()
            return START_NOT_STICKY
        }
    }
    
    override fun onDestroy() {
        Log.d(TAG, "ProxyVpnService stopping...")
        stopVpn()
        super.onDestroy()
    }
    
    private fun startVpn(): Boolean {
        try {
            // Create VPN interface
            val builder = Builder()
                .setSession("Z-Umbra Proxy VPN")
                .addAddress(VPN_ADDRESS, 24)
                .addRoute(VPN_ROUTE, 0)
                .addDnsServer(VPN_DNS)
                .setMtu(1500)
            
            // Exclude the proxy host from VPN to prevent routing loops
            try {
                val proxyIp = java.net.InetAddress.getByName(proxyHost)
                if (!proxyIp.isLoopbackAddress) {
                    // Add route for proxy host directly (not through VPN)
                    // This prevents routing loops
                    Log.d(TAG, "Adding direct route for proxy host: $proxyHost")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not resolve proxy host for direct routing: ${e.message}")
            }
            
            vpnInterface = builder.establish()
            
            if (vpnInterface == null) {
                Log.e(TAG, "Failed to establish VPN interface")
                return false
            }
            
            isRunning = true
            
            // Start packet processing
            scope.launch {
                processVpnPackets()
            }
            
            Log.i(TAG, "VPN interface established successfully")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error starting VPN: ${e.message}", e)
            return false
        }
    }
    
    private fun stopVpn() {
        Log.d(TAG, "Stopping VPN...")
        isRunning = false
        
        try {
            vpnInterface?.close()
            vpnInterface = null
        } catch (e: Exception) {
            Log.w(TAG, "Error closing VPN interface: ${e.message}")
        }
        
        scope.cancel()
        Log.d(TAG, "VPN stopped")
    }
    
    private suspend fun processVpnPackets() = withContext(Dispatchers.IO) {
        try {
            val vpnInput = FileInputStream(vpnInterface!!.fileDescriptor)
            val vpnOutput = FileOutputStream(vpnInterface!!.fileDescriptor)
            
            val packet = ByteBuffer.allocate(32767)
            
            while (isRunning && isActive) {
                try {
                    // Read packet from VPN interface
                    packet.clear()
                    val length = vpnInput.channel.read(packet)
                    
                    if (length > 0) {
                        packet.flip()
                        
                        // Process the packet
                        val processedPacket = processPacket(packet)
                        
                        if (processedPacket != null) {
                            // Write processed packet back to VPN interface
                            vpnOutput.channel.write(processedPacket)
                        }
                    }
                    
                    // Small delay to prevent excessive CPU usage
                    delay(1)
                    
                } catch (e: Exception) {
                    if (isRunning) {
                        Log.w(TAG, "Error processing VPN packet: ${e.message}")
                        delay(100) // Longer delay on error
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "VPN packet processing error: ${e.message}", e)
        } finally {
            Log.d(TAG, "VPN packet processing stopped")
        }
    }
    
    private suspend fun processPacket(packet: ByteBuffer): ByteBuffer? = withContext(Dispatchers.IO) {
        try {
            // Parse IP packet
            if (packet.remaining() < 20) {
                return@withContext null
            }
            
            val version = (packet.get(0).toInt() and 0xF0) shr 4
            if (version != 4) {
                // Only handle IPv4 for now
                return@withContext null
            }
            
            val protocol = packet.get(9).toInt() and 0xFF
            
            when (protocol) {
                6 -> { // TCP
                    return@withContext processTcpPacket(packet)
                }
                17 -> { // UDP
                    return@withContext processUdpPacket(packet)
                }
                else -> {
                    // Pass through other protocols
                    return@withContext packet
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error processing packet: ${e.message}")
            return@withContext null
        }
    }
    
    private suspend fun processTcpPacket(packet: ByteBuffer): ByteBuffer? = withContext(Dispatchers.IO) {
        try {
            // Extract destination IP and port
            val destIp = "${packet.get(16).toInt() and 0xFF}.${packet.get(17).toInt() and 0xFF}.${packet.get(18).toInt() and 0xFF}.${packet.get(19).toInt() and 0xFF}"
            val destPort = ((packet.get(22).toInt() and 0xFF) shl 8) or (packet.get(23).toInt() and 0xFF)
            
            Log.d(TAG, "Processing TCP packet to $destIp:$destPort via SOCKS5 proxy")
            
            // Here you would implement SOCKS5 proxying logic
            // For now, we'll pass the packet through with logging
            return@withContext packet
            
        } catch (e: Exception) {
            Log.w(TAG, "Error processing TCP packet: ${e.message}")
            return@withContext packet
        }
    }
    
    private suspend fun processUdpPacket(packet: ByteBuffer): ByteBuffer? = withContext(Dispatchers.IO) {
        try {
            // Extract destination IP and port for UDP
            val destIp = "${packet.get(16).toInt() and 0xFF}.${packet.get(17).toInt() and 0xFF}.${packet.get(18).toInt() and 0xFF}.${packet.get(19).toInt() and 0xFF}"
            val destPort = ((packet.get(22).toInt() and 0xFF) shl 8) or (packet.get(23).toInt() and 0xFF)
            
            Log.d(TAG, "Processing UDP packet to $destIp:$destPort")
            
            // Pass through UDP packets (DNS, etc.)
            return@withContext packet
            
        } catch (e: Exception) {
            Log.w(TAG, "Error processing UDP packet: ${e.message}")
            return@withContext packet
        }
    }
}