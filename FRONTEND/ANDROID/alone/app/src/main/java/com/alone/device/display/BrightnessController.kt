package com.alone.device.display

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.alone.device.DeviceObservation

/**
 * Controller for brightness queries and display settings (Section 9, 20).
 */
class BrightnessController(private val context: Context) {

    val reader: DisplayStateReader = DisplayStateReader(context)

    fun openDisplaySettings(): DeviceObservation {
        return try {
            val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            DeviceObservation(success = true, details = "Opened display settings.")
        } catch (e: Exception) {
            DeviceObservation(success = false, details = "Failed to open display settings: ${e.message}")
        }
    }

    fun getBrightness(): Int = reader.getBrightness()
}
