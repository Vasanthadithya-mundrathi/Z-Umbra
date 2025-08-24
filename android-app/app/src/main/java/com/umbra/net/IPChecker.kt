package com.umbra.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URL
import java.util.*

/**
 * IPChecker provides comprehensive IP address and network information
 */
object IPChecker {
    
    data class IPInfo(
        val localIP: String = "Unknown",
        val publicIP: String = "Unknown",
        val wifiIP: String = "Unknown", 
        val networkType: String = "Unknown",
        val isConnected: Boolean = false,
        val ssid: String = "Unknown"
    )
    
    /**
     * Gets comprehensive IP information for the device
     */
    suspend fun getIPInfo(context: Context): IPInfo = withContext(Dispatchers.IO) {
        try {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            
            val isConnected = isNetworkAvailable(connectivityManager)
            val networkType = getNetworkType(connectivityManager)
            val localIP = getLocalIPAddress()
            val wifiIP = getWifiIPAddress(wifiManager)
            val ssid = getWifiSSID(wifiManager)
            val publicIP = getPublicIPAddress()
            
            IPInfo(
                localIP = localIP,
                publicIP = publicIP,
                wifiIP = wifiIP,
                networkType = networkType,
                isConnected = isConnected,
                ssid = ssid
            )
        } catch (e: Exception) {
            IPInfo(
                localIP = "Error: ${e.message}",
                publicIP = "Error: ${e.message}",
                wifiIP = "Error: ${e.message}",
                networkType = "Error",
                isConnected = false,
                ssid = "Error"
            )
        }
    }
    
    /**
     * Gets the local IP address of the device
     */
    private fun getLocalIPAddress(): String {
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (networkInterface in interfaces) {
                val addresses = Collections.list(networkInterface.inetAddresses)
                for (address in addresses) {
                    if (!address.isLoopbackAddress) {
                        val hostAddress = address.hostAddress
                        if (hostAddress != null && !address.isLinkLocalAddress) {
                            // Prefer IPv4 addresses
                            if (address is java.net.Inet4Address) {
                                return hostAddress
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            return "Error: ${e.message}"
        }
        return "Not Available"
    }
    
    /**
     * Gets the WiFi IP address
     */
    private fun getWifiIPAddress(wifiManager: WifiManager): String {
        try {
            val wifiInfo = wifiManager.connectionInfo
            val ipInt = wifiInfo.ipAddress
            
            if (ipInt != 0) {
                return String.format(
                    Locale.getDefault(),
                    "%d.%d.%d.%d",
                    (ipInt and 0xff),
                    (ipInt shr 8 and 0xff),
                    (ipInt shr 16 and 0xff),
                    (ipInt shr 24 and 0xff)
                )
            }
        } catch (e: Exception) {
            return "Error: ${e.message}"
        }
        return "Not Connected"
    }
    
    /**
     * Gets the current WiFi SSID
     */
    private fun getWifiSSID(wifiManager: WifiManager): String {
        try {
            val wifiInfo = wifiManager.connectionInfo
            var ssid = wifiInfo.ssid
            if (ssid != null) {
                // Remove quotes if present
                if (ssid.startsWith("\"") && ssid.endsWith("\"")) {
                    ssid = ssid.substring(1, ssid.length - 1)
                }
                return ssid
            }
        } catch (e: Exception) {
            return "Error: ${e.message}"
        }
        return "Not Connected"
    }
    
    /**
     * Gets the public IP address by querying an external service
     */
    private suspend fun getPublicIPAddress(): String = withContext(Dispatchers.IO) {
        try {
            // Try multiple services for reliability
            val services = listOf(
                "https://api.ipify.org",
                "https://icanhazip.com",
                "https://ipinfo.io/ip"
            )
            
            for (service in services) {
                try {
                    val url = URL(service)
                    val connection = url.openConnection()
                    connection.connectTimeout = 5000
                    connection.readTimeout = 5000
                    
                    val response = connection.getInputStream().bufferedReader().readText().trim()
                    
                    // Validate IP format
                    if (isValidIPAddress(response)) {
                        return@withContext response
                    }
                } catch (e: Exception) {
                    // Try next service
                    continue
                }
            }
            
            "Service Unavailable"
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }
    
    /**
     * Checks if the device has an active network connection
     */
    private fun isNetworkAvailable(connectivityManager: ConnectivityManager): Boolean {
        try {
            val activeNetwork = connectivityManager.activeNetwork ?: return false
            val networkCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
            
            return networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                   networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (e: Exception) {
            return false
        }
    }
    
    /**
     * Gets the current network type
     */
    private fun getNetworkType(connectivityManager: ConnectivityManager): String {
        try {
            val activeNetwork = connectivityManager.activeNetwork ?: return "Disconnected"
            val networkCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return "Unknown"
            
            return when {
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Unknown"
            }
        } catch (e: Exception) {
            return "Error: ${e.message}"
        }
    }
    
    /**
     * Validates if a string is a valid IP address
     */
    private fun isValidIPAddress(ip: String): Boolean {
        try {
            val parts = ip.split(".")
            if (parts.size != 4) return false
            
            for (part in parts) {
                val num = part.toIntOrNull() ?: return false
                if (num < 0 || num > 255) return false
            }
            return true
        } catch (e: Exception) {
            return false
        }
    }
    
    /**
     * Gets a quick local IP check (fast, no network calls)
     */
    fun getQuickLocalIP(): String {
        return try {
            getLocalIPAddress()
        } catch (e: Exception) {
            "Unavailable"
        }
    }
}