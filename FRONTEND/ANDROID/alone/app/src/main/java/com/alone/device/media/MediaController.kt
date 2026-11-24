package com.alone.device.media

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import com.alone.device.DeviceObservation

/**
 * Dispatches media key events (Play, Pause, Next, Previous) (Section 9).
 */
class MediaController(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun playPause(): DeviceObservation {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun next(): DeviceObservation {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun previous(): DeviceObservation {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    private fun dispatchMediaKey(keyCode: Int): DeviceObservation {
        if (audioManager == null) {
            return DeviceObservation(success = false, details = "Audio service not available.")
        }
        val down = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
        val up = KeyEvent(KeyEvent.ACTION_UP, keyCode)
        audioManager.dispatchMediaKeyEvent(down)
        audioManager.dispatchMediaKeyEvent(up)
        return DeviceObservation(success = true, details = "Dispatched media event.")
    }
}
