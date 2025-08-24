package com.umbra.service

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Base64

/**
 * Simplified host discovery for demo
 * Scans for Z_Umbra hotspots and makes them available to clients
 */
class DemoHostDiscovery(private val context: Context) {
    companion object {
        private const val TAG = "DemoHostDiscovery"
    }
    
    data class DemoHost(
        val ssid: String,
        val password: String = "umbra2024", // Default demo password
        val hostAddress: String = "0x742d35Cc6634C0532925a3b844Bc9e7595f0bEb4",
        val signalStrength: Int = -50,
        val hostIp: String = "192.168.43.1"
    )
    
    /**
     * Scan for Z_Umbra hotspots
     */
    @Suppress("DEPRECATION")
    suspend fun scanForHosts(): List<DemoHost> = withContext(Dispatchers.IO) {
        val hosts = mutableListOf<DemoHost>()
        
        try {
            val wifi = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
            
            // Start scan
            Log.d(TAG, "Starting WiFi scan for Z_Umbra hotspots...")
            wifi.startScan()
            
            // Wait for scan results
            delay(2000)
            
            val scanResults = wifi.scanResults
            Log.d(TAG, "Found ${scanResults?.size ?: 0} total WiFi networks")
            
            // Find Z_Umbra hotspots
            scanResults?.forEach { result ->
                if (result.SSID.contains("Umbra", ignoreCase = true) || 
                    result.SSID.startsWith("Z_")) {
                    Log.d(TAG, "✅ Found Z-Umbra hotspot: ${result.SSID}")
                    hosts.add(
                        DemoHost(
                            ssid = result.SSID,
                            signalStrength = result.level
                        )
                    )
                }
            }
            
            // Always add a demo host for testing
            if (hosts.isEmpty()) {
                Log.d(TAG, "No real hotspots found, adding demo host for testing")
                hosts.add(
                    DemoHost(
                        ssid = "Z_Umbra_Demo",
                        signalStrength = -45
                    )
                )
            }
            
            Log.d(TAG, "Returning ${hosts.size} hosts")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error scanning for hosts", e)
            // Return demo host on error
            hosts.add(
                DemoHost(
                    ssid = "Z_Umbra_Demo",
                    signalStrength = -45
                )
            )
        }
        
        return@withContext hosts
    }
    
    /**
     * Create connection payload for blockchain
     */
    fun createConnectionPayload(host: DemoHost): String {
        val json = """{"ssid":"${host.ssid}","password":"${host.password}","proxyPort":1080,"hostIp":"${host.hostIp}"}"""
        return Base64.getEncoder().encodeToString(json.toByteArray())
    }
}
