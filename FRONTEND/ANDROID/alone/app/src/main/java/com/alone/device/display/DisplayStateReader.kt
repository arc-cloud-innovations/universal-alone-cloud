package com.alone.device.display

import android.content.Context
import android.provider.Settings

/**
 * Reads display state and brightness level (Section 9, 38).
 */
class DisplayStateReader(private val context: Context) {

    fun getBrightness(): Int {
        return try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (e: Exception) {
            -1
        }
    }
}
