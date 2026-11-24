package com.alone.device.connectivity

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.alone.device.DeviceObservation

/**
 * Checks Bluetooth state and opens Bluetooth settings safely (Section 9, 20).
 */
class BluetoothController(private val context: Context) {

    fun isBluetoothEnabled(): Boolean {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        return adapter?.isEnabled == true
    }

    fun openBluetoothSettings(): DeviceObservation {
        return try {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            DeviceObservation(success = true, details = "Opened Bluetooth settings.")
        } catch (e: Exception) {
            DeviceObservation(success = false, details = "Failed to open Bluetooth settings: ${e.message}")
        }
    }
}
