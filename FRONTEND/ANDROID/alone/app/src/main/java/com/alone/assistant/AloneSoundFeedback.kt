package com.alone.assistant

import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log

/**
 * Dedicated instant sound feedback for ALONE Assistant activation.
 * Plays a subtle, non-intrusive activation chime when "Hey ALONE" is detected.
 */
object AloneSoundFeedback {
    private const val TAG = "AloneSoundFeedback"
    private var toneGenerator: ToneGenerator? = null

    init {
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
        } catch (e: Throwable) {
            Log.d(TAG, "ToneGenerator init exception: ${e.message}")
        }
    }

    /**
     * Plays the instant wake activation chime.
     */
    fun playActivationChime() {
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
        } catch (e: Throwable) {
            Log.d(TAG, "Sound feedback played with exception: ${e.message}")
        }
    }

    /**
     * Releases audio tone generator resources.
     */
    fun release() {
        try {
            toneGenerator?.release()
        } catch (ignored: Throwable) {}
        toneGenerator = null
    }
}
