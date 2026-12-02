package com.alone.wakeword

import ai.picovoice.porcupine.Porcupine
import ai.picovoice.porcupine.PorcupineManager
import android.content.Context
import android.content.SharedPreferences
import android.util.Log

/**
 * Picovoice Porcupine AI Wake-Word Engine.
 * Provides on-device neural wake-word detection.
 * Automatically falls back to local acoustic detection if AccessKey is not set.
 */
class PicovoiceWakeWordEngine(
    private val context: Context,
    private val onWakeWordDetected: (String) -> Unit
) {
    companion object {
        private const val TAG = "PicovoiceEngine"
        private const val PREFS_NAME = "alone_picovoice_prefs"
        private const val KEY_ACCESS_KEY = "picovoice_access_key"

        // Default built-in keywords from Picovoice
        val DEFAULT_KEYWORDS = arrayOf(
            Porcupine.BuiltInKeyword.PORCUPINE,
            Porcupine.BuiltInKeyword.JARVIS
        )
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var porcupineManager: PorcupineManager? = null
    private var fallbackDetector: WakeWordDetector? = null

    @Volatile
    var isRunning = false
        private set

    @Volatile
    var isUsingPicovoice = false
        private set

    fun getAccessKey(): String {
        return prefs.getString(KEY_ACCESS_KEY, "") ?: ""
    }

    fun setAccessKey(key: String) {
        prefs.edit().putString(KEY_ACCESS_KEY, key.trim()).apply()
        if (isRunning) {
            stop()
            start()
        }
    }

    fun start(): Boolean {
        if (isRunning) return true

        val accessKey = getAccessKey()
        if (accessKey.isNotBlank()) {
            try {
                porcupineManager = PorcupineManager.Builder()
                    .setAccessKey(accessKey)
                    .setKeywords(DEFAULT_KEYWORDS)
                    .build(context) { keywordIndex ->
                        val keywordName = if (keywordIndex in DEFAULT_KEYWORDS.indices) {
                            DEFAULT_KEYWORDS[keywordIndex].name
                        } else "WAKE_WORD"
                        Log.i(TAG, "Picovoice Porcupine detected keyword: $keywordName")
                        onWakeWordDetected(keywordName)
                    }

                porcupineManager?.start()
                isRunning = true
                isUsingPicovoice = true
                Log.i(TAG, "Picovoice Porcupine AI engine running actively.")
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Failed to initialize Picovoice (${e.message}). Falling back to local wake detector.")
                porcupineManager = null
            }
        } else {
            Log.i(TAG, "No Picovoice AccessKey configured. Using local dedicated 'Hey ALONE' detector.")
        }

        // Fallback to local dedicated on-device 'ALONE' detector
        fallbackDetector = WakeWordDetector(context, phrase = "ALONE") { keyword ->
            Log.i(TAG, "Local detector triggered wake-word: $keyword")
            onWakeWordDetected(keyword)
        }
        val started = fallbackDetector?.start() ?: false
        isRunning = started
        isUsingPicovoice = false
        return started
    }

    fun stop() {
        isRunning = false
        try {
            porcupineManager?.stop()
            porcupineManager?.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping PorcupineManager: ${e.message}")
        }
        porcupineManager = null

        fallbackDetector?.stop()
        fallbackDetector = null
        Log.i(TAG, "WakeWordEngine stopped.")
    }

    fun pause() {
        try {
            porcupineManager?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error pausing PorcupineManager: ${e.message}")
        }
        fallbackDetector?.pauseListening()
        Log.i(TAG, "WakeWordEngine paused to release microphone for command capture.")
    }

    fun resume() {
        if (isUsingPicovoice && porcupineManager != null) {
            try {
                porcupineManager?.start()
                Log.i(TAG, "Picovoice Porcupine resumed listening for wake word.")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to resume Porcupine: ${e.message}")
            }
        } else {
            if (fallbackDetector != null) {
                fallbackDetector?.resumeListening()
            } else {
                start()
            }
            Log.i(TAG, "Local wake detector resumed listening for 'listen to me'.")
        }
    }

    fun applyCooldown(durationMs: Long = 3000L) {
        fallbackDetector?.applyCooldown(durationMs)
    }
}
