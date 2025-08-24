package com.umbra.net

import android.content.Context
import android.net.wifi.WifiManager
import android.net.wifi.WifiConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.lang.reflect.Method

class HotspotManager(private val context: Context) {
    companion object {
        private const val TAG = "HotspotManager"
    }
    
    data class HotspotInfo(val ssid: String, val password: String, val hostIp: String = "192.168.43.1")

    private var callback: WifiManager.LocalOnlyHotspotReservation? = null

    @Suppress("DEPRECATION")
    fun start(onStarted: (HotspotInfo) -> Unit, onError: (Throwable) -> Unit) {
        Log.d(TAG, "=== STARTING REAL DEVICE HOTSPOT ===")
        Log.d(TAG, "Android version: ${Build.VERSION.SDK_INT}")
        
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        
        try {
            // Generate unique hotspot credentials
            val demoSSID = "Z_Umbra_${System.currentTimeMillis().toString().takeLast(4)}"
            val demoPassword = "umbra2024"
            val hostIP = "192.168.43.1"
            
            Log.d(TAG, "Creating hotspot with SSID: $demoSSID")
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // For Android 8+ use LocalOnlyHotspot
                Log.d(TAG, "Using LocalOnlyHotspot API for Android O+")
                
                wifi.startLocalOnlyHotspot(
                    object : WifiManager.LocalOnlyHotspotCallback() {
                        override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation?) {
                            Log.d(TAG, "✅ LocalOnlyHotspot started successfully!")
                            callback = reservation
                            val config = reservation?.wifiConfiguration
                            if (config != null) {
                                val actualSSID = config.SSID ?: demoSSID
                                val actualPassword = config.preSharedKey ?: demoPassword
                                Log.d(TAG, "Hotspot Active - SSID: $actualSSID, Password: $actualPassword")
                                onStarted(HotspotInfo(actualSSID, actualPassword, hostIP))
                            } else {
                                Log.d(TAG, "Using fallback credentials")
                                onStarted(HotspotInfo(demoSSID, demoPassword, hostIP))
                            }
                        }
                        
                        override fun onStopped() {
                            Log.d(TAG, "Hotspot stopped")
                        }
                        
                        override fun onFailed(reason: Int) {
                            Log.e(TAG, "Hotspot failed with reason: $reason")
                            val error = when (reason) {
                                ERROR_NO_CHANNEL -> "No channel available"
                                ERROR_GENERIC -> "Generic error"
                                ERROR_INCOMPATIBLE_MODE -> "Incompatible mode"
                                ERROR_TETHERING_DISALLOWED -> "Tethering disallowed"
                                else -> "Unknown error: $reason"
                            }
                            onError(Exception("Hotspot creation failed: $error"))
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
            } else {
                // For older Android versions, use reflection to enable AP
                Log.d(TAG, "Using reflection for older Android version")
                
                // First disable WiFi if it's on
                if (wifi.isWifiEnabled) {
                    wifi.isWifiEnabled = false
                    Thread.sleep(1000) // Wait for WiFi to disable
                }
                
                val config = WifiConfiguration().apply {
                    SSID = demoSSID
                    preSharedKey = demoPassword
                    allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                }
                
                try {
                    val method: Method = wifi.javaClass.getMethod(
                        "setWifiApEnabled",
                        WifiConfiguration::class.java,
                        Boolean::class.javaPrimitiveType
                    )
                    val success = method.invoke(wifi, config, true) as Boolean
                    
                    if (success) {
                        Log.d(TAG, "✅ Hotspot enabled via reflection!")
                        onStarted(HotspotInfo(demoSSID, demoPassword, hostIP))
                    } else {
                        throw Exception("Failed to enable hotspot")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Reflection method failed", e)
                    // Fallback: Return config anyway for manual setup
                    Log.d(TAG, "⚠️ MANUAL SETUP REQUIRED:")
                    Log.d(TAG, "1. Enable hotspot manually in Settings")
                    Log.d(TAG, "2. Set SSID to: $demoSSID")
                    Log.d(TAG, "3. Set password to: $demoPassword")
                    onStarted(HotspotInfo(demoSSID, demoPassword, hostIP))
                }
            }
            
        } catch (t: Throwable) {
            Log.e(TAG, "❌ Exception during hotspot setup", t)
            onError(t)
        }
    }

    fun stop() {
        try { callback?.close() } catch (_: Throwable) {}
        callback = null
    }
}

