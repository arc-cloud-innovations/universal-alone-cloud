package com.alone.device.media

import android.content.Context
import android.media.AudioManager
import com.alone.device.DeviceObservation

/**
 * Adjusts and queries Android audio streams (Music, Ring, Notification) (Section 9).
 */
class VolumeController(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun getVolume(streamType: Int = AudioManager.STREAM_MUSIC): Int {
        return audioManager?.getStreamVolume(streamType) ?: 0
    }

    fun getMaxVolume(streamType: Int = AudioManager.STREAM_MUSIC): Int {
        return audioManager?.getStreamMaxVolume(streamType) ?: 15
    }

    fun adjustVolume(direction: Int, streamType: Int = AudioManager.STREAM_MUSIC): DeviceObservation {
        if (audioManager == null) {
            return DeviceObservation(success = false, details = "Audio service not available.")
        }
        val flag = AudioManager.FLAG_SHOW_UI
        val adjustDir = if (direction > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        audioManager.adjustStreamVolume(streamType, adjustDir, flag)
        val current = getVolume(streamType)
        return DeviceObservation(
            success = true,
            details = "Volume adjusted to $current / ${getMaxVolume(streamType)}"
        )
    }

    fun setVolume(level: Int, streamType: Int = AudioManager.STREAM_MUSIC): DeviceObservation {
        if (audioManager == null) {
            return DeviceObservation(success = false, details = "Audio service not available.")
        }
        val max = getMaxVolume(streamType)
        val target = level.coerceIn(0, max)
        audioManager.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
        return DeviceObservation(success = true, details = "Volume set to $target / $max")
    }
}
