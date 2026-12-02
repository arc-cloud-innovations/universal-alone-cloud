package com.alone.device.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build

data class NetworkState(
    val isConnected: Boolean,
    val isWifi: Boolean,
    val isCellular: Boolean
)

/**
 * Reads active network connectivity states (Section 9, 38).
 */
class NetworkStateReader(private val context: Context) {

    fun getNetworkState(): NetworkState {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkState(isConnected = false, isWifi = false, isCellular = false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork ?: return NetworkState(isConnected = false, isWifi = false, isCellular = false)
            val caps = cm.getNetworkCapabilities(network) ?: return NetworkState(isConnected = false, isWifi = false, isCellular = false)

            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val isConnected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

            return NetworkState(isConnected = isConnected, isWifi = isWifi, isCellular = isCellular)
        } else {
            @Suppress("DEPRECATION")
            val info = cm.activeNetworkInfo
            @Suppress("DEPRECATION")
            val isConnected = info?.isConnectedOrConnecting == true
            @Suppress("DEPRECATION")
            val isWifi = info?.type == ConnectivityManager.TYPE_WIFI
            @Suppress("DEPRECATION")
            val isCellular = info?.type == ConnectivityManager.TYPE_MOBILE

            return NetworkState(isConnected = isConnected, isWifi = isWifi, isCellular = isCellular)
        }
    }
}
