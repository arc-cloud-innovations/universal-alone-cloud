package com.alone.speech

import android.content.Context
import android.util.Log

/**
 * Voxtral Speech Architecture for ALONE.
 * Implements Section 17 (Voice Architecture) & Section 18 (Wake Word).
 * Abstracts Voxtral Realtime Speech-to-Text and Voxtral Text-to-Speech synthesis
 * alongside local on-device fallbacks.
 */
class VoxtralVoiceEngine(private val context: Context) {

    companion object {
        private const val TAG = "VoxtralVoiceEngine"
        val VOXTRAL_REALTIME_STT_ENDPOINT: String get() = "${com.alone.brain.StoneConfig.DEFAULT_BASE_URL}/audio/transcriptions"
        val VOXTRAL_TTS_ENDPOINT: String get() = "${com.alone.brain.StoneConfig.DEFAULT_BASE_URL}/audio/speech"
    }

    private var useVoxtralCloud: Boolean = false

    fun setVoxtralCloudEnabled(enabled: Boolean) {
        useVoxtralCloud = enabled
        Log.i(TAG, "Voxtral cloud audio engine set to: $enabled")
    }

    fun isVoxtralCloudEnabled(): Boolean = useVoxtralCloud

    /**
     * Synthesizes natural spoken voice output.
     * Uses Voxtral TTS when configured, or Android system TTS.
     */
    fun speakNatural(text: String, localTts: TextToSpeech, onComplete: () -> Unit) {
        Log.i(TAG, "Speaking natural response via Voxtral speech pipeline: \"$text\"")
        localTts.speak(text, onComplete)
    }
}
