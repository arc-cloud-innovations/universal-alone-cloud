package com.alone.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Speech Recognition Manager for ALONE.
 * Coordinates user speech capture, partial streaming, and wake-phrase stripping.
 *
 * Automatically stops microphone capture upon completion or timeout
 * to prevent continuous listening and background mic leaks.
 */
class AloneSpeechManager(
    private val context: Context,
    private val onPartialText: ((String) -> Unit)? = null,
    private val onFinalText: (String) -> Unit,
    private val onRmsChanged: ((Float) -> Unit)? = null,
    private val onError: (String) -> Unit
) {

    companion object {
        private const val TAG = "AloneSpeechManager"

        /**
         * Strips wake words from user queries before dispatching to Mistral.
         * Example: "Hey ALONE, open YouTube" -> "open YouTube"
         */
        fun stripWakePhrase(query: String): String {
            val trimmed = query.trim()
            val regex = Regex("^(hey alone|alone|listen to me|hey alon|alon)[,\\s]+", RegexOption.IGNORE_CASE)
            val cleaned = trimmed.replace(regex, "").trim()
            return cleaned.ifBlank { trimmed }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechToText: SpeechToText? = null
    private var isSessionActive = false

    init {
        speechToText = SpeechToText(
            context = context,
            onResult = { rawText ->
                if (!isSessionActive) return@SpeechToText
                isSessionActive = false
                val cleanCommand = stripWakePhrase(rawText)
                Log.i(TAG, "Final command captured: \"$cleanCommand\" (raw: \"$rawText\")")
                stopListening()
                onFinalText(cleanCommand)
            },
            onPartialResult = { partial ->
                if (!isSessionActive) return@SpeechToText
                val cleanPartial = stripWakePhrase(partial)
                onPartialText?.invoke(cleanPartial)
            },
            onRmsChangedCallback = { rms ->
                if (isSessionActive) {
                    onRmsChanged?.invoke(rms)
                }
            },
            onError = { errorMsg ->
                if (!isSessionActive) return@SpeechToText
                isSessionActive = false
                Log.w(TAG, "Speech recognition ended with error: $errorMsg")
                stopListening()
                onError(errorMsg)
            }
        )
    }

    val isListening: Boolean
        get() = isSessionActive && speechToText?.isListening == true

    fun startListening() {
        Log.i(TAG, "Starting speech recognition on-demand...")
        isSessionActive = true
        speechToText?.startListening()
    }

    fun stopListening() {
        Log.i(TAG, "Stopping speech recognition and releasing mic...")
        isSessionActive = false
        speechToText?.stopListening()
    }

    fun cancelListening() {
        Log.i(TAG, "Cancelling speech recognition...")
        isSessionActive = false
        speechToText?.cancelListening()
    }

    fun release() {
        speechToText?.release()
        speechToText = null
    }
}
