package com.alone.device.connectivity

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.provider.Settings
import com.alone.device.DeviceObservation

/**
 * Checks Wi-Fi status and opens Wi-Fi settings safely when direct toggle is restricted by Android (Section 9, 20).
 */
class WifiController(private val context: Context) {

    fun isWifiEnabled(): Boolean {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return wm?.isWifiEnabled == true
    }

    fun openWifiSettings(): DeviceObservation {
        return try {
            val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            DeviceObservation(success = true, details = "Opened Wi-Fi settings.")
        } catch (e: Exception) {
            DeviceObservation(success = false, details = "Failed to open Wi-Fi settings: ${e.message}")
        }
    }
}
