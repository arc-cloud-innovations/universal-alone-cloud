package com.alone.speech

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer as AndroidSpeechRecognizer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Android Speech-To-Text engine with Whisper.cpp open-source AI integration.
 *
 * Prioritizes on-device Whisper.cpp for resilient, offline speech transcription
 * free from Google SpeechRecognizer timeouts (error 7). Automatically falls back to
 * platform AndroidSpeechRecognizer if the model is still loading.
 */
class SpeechToText(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onPartialResult: ((String) -> Unit)? = null,
    private val onRmsChangedCallback: ((Float) -> Unit)? = null,
    private val onError: (String) -> Unit
) : RecognitionListener {

    companion object {
        private const val TAG = "SpeechToText"
        private const val LISTENING_WATCHDOG_MS = 60000L
    }

    private var speechRecognizer: AndroidSpeechRecognizer? = null
    private var whisperRecognizer: WhisperSpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var isSystemMuted = false

    @Volatile
    var isListening = false
        private set

    @Synchronized
    private fun muteBeeps() {
        try {
            audioManager?.let { am ->
                if (!isSystemMuted) {
                    am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
                    isSystemMuted = true
                }
            }
        } catch (e: Throwable) {
            Log.d(TAG, "Mute system audio failed: ${e.message}")
        }
    }

    @Synchronized
    private fun unmuteBeeps() {
        try {
            audioManager?.let { am ->
                if (isSystemMuted) {
                    am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
                    isSystemMuted = false
                }
            }
        } catch (e: Throwable) {
            Log.d(TAG, "Unmute system audio failed: ${e.message}")
        }
    }

    @Volatile
    var isUsingWhisper = false
        private set

    init {
        // Pre-warm Whisper.cpp model in background
        scope.launch {
            WhisperModelManager.getOrCreateContext(context)
        }

        whisperRecognizer = WhisperSpeechRecognizer(
            context = context,
            onResult = { text ->
                mainHandler.removeCallbacks(watchdogRunnable)
                isListening = false
                Log.i(TAG, "Whisper STT final result: \"$text\"")
                onResult(text)
            },
            onPartialResult = onPartialResult,
            onRmsChanged = onRmsChangedCallback,
            onError = { errorMsg ->
                mainHandler.removeCallbacks(watchdogRunnable)
                isListening = false
                Log.w(TAG, "Whisper STT ended: $errorMsg")
                onError(errorMsg)
            }
        )
    }

    private val watchdogRunnable = Runnable {
        if (isListening) {
            Log.w(TAG, "Speech recognition watchdog reached timeout.")
            cancelListening()
            onError("Listening timed out.")
        }
    }

    private fun resetRecognizer() {
        mainHandler.removeCallbacks(watchdogRunnable)
        isListening = false
        try {
            speechRecognizer?.setRecognitionListener(null)
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error destroying speechRecognizer: ${e.message}")
        }
        speechRecognizer = null
    }

    private fun getOrCreateRecognizer(): AndroidSpeechRecognizer? {
        if (speechRecognizer == null) {
            if (!AndroidSpeechRecognizer.isRecognitionAvailable(context)) {
                Log.e(TAG, "Speech recognition is not available on this device.")
                return null
            }
            try {
                speechRecognizer = AndroidSpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(this@SpeechToText)
                }
                Log.i(TAG, "Created fresh SpeechRecognizer instance.")
            } catch (e: Exception) {
                Log.e(TAG, "Error creating SpeechRecognizer: ${e.message}")
                speechRecognizer = null
            }
        }
        return speechRecognizer
    }

    @Volatile
    var keepListeningUntilUserStops = false
        private set

    fun startListening() {
        mainHandler.post {
            keepListeningUntilUserStops = true
            if (isListening) {
                Log.d(TAG, "Already listening, ignoring redundant startListening.")
                return@post
            }
            startListeningInternal()
        }
    }

    private fun startListeningInternal() {
        if (!keepListeningUntilUserStops) return

        // Mute system stream so platform SpeechRecognizer doesn't play disturbing start chime
        muteBeeps()

        // 1. Prioritize platform Android SpeechRecognizer for real-time, low-latency recognition
        val recognizer = getOrCreateRecognizer()
        if (recognizer != null) {
            isUsingWhisper = false
            try {
                val locale = Locale.getDefault()
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
                }

                isListening = true
                recognizer.startListening(intent)
                Log.i(TAG, "Android SpeechRecognizer listening silently (Locale: ${locale.toLanguageTag()})")

                mainHandler.removeCallbacks(watchdogRunnable)
                mainHandler.postDelayed({ unmuteBeeps() }, 800L)
                return
            } catch (e: Exception) {
                Log.w(TAG, "Failed to start platform SpeechRecognizer: ${e.message}. Falling back to Whisper.")
                unmuteBeeps()
                resetRecognizer()
            }
        }

        // 2. Fallback to Whisper.cpp if system recognizer unavailable
        isUsingWhisper = true
        isListening = true
        Log.i(TAG, "Starting speech recognition using Whisper fallback...")
        whisperRecognizer?.startListening()
        mainHandler.postDelayed({ unmuteBeeps() }, 800L)
    }

    fun stopListening() {
        mainHandler.post {
            keepListeningUntilUserStops = false
            mainHandler.removeCallbacks(watchdogRunnable)
            muteBeeps()
            isListening = false
            if (isUsingWhisper) {
                whisperRecognizer?.stopListening()
            } else if (speechRecognizer != null) {
                try {
                    speechRecognizer?.stopListening()
                } catch (e: Exception) {
                    Log.w(TAG, "Error calling stopListening: ${e.message}")
                }
            }
            mainHandler.postDelayed({ unmuteBeeps() }, 400L)
        }
    }

    fun cancelListening() {
        mainHandler.post {
            keepListeningUntilUserStops = false
            mainHandler.removeCallbacks(watchdogRunnable)
            muteBeeps()
            isListening = false
            whisperRecognizer?.cancelListening()
            resetRecognizer()
            mainHandler.postDelayed({ unmuteBeeps() }, 400L)
        }
    }

    override fun onResults(results: Bundle?) {
        mainHandler.removeCallbacks(watchdogRunnable)
        keepListeningUntilUserStops = false
        isListening = false
        val matches = results?.getStringArrayList(AndroidSpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()?.trim() ?: ""
        Log.i(TAG, "Android speech transcription final result: \"$text\"")
        if (text.isNotBlank()) {
            onResult(text)
        } else {
            onError("No speech recognized")
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(AndroidSpeechRecognizer.RESULTS_RECOGNITION)
        val partial = matches?.firstOrNull()?.trim() ?: ""
        if (partial.isNotBlank()) {
            Log.d(TAG, "Partial speech: \"$partial\"")
            onPartialResult?.invoke(partial)
        }
    }

    override fun onError(error: Int) {
        Log.w(TAG, "Android STT onError received code: $error. keepListeningUntilUserStops=$keepListeningUntilUserStops")

        // Stop listening cleanly and release mic
        keepListeningUntilUserStops = false
        mainHandler.removeCallbacks(watchdogRunnable)
        isListening = false
        muteBeeps()
        mainHandler.postDelayed({ unmuteBeeps() }, 400L)

        val errorMessage = when (error) {
            AndroidSpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized"
            AndroidSpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech input timeout"
            AndroidSpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
            AndroidSpeechRecognizer.ERROR_CLIENT -> "Client-side error"
            AndroidSpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
            AndroidSpeechRecognizer.ERROR_NETWORK -> "Network error occurred"
            AndroidSpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
            AndroidSpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy"
            AndroidSpeechRecognizer.ERROR_SERVER -> "Server-side error"
            else -> "Speech recognition error ($error)"
        }
        Log.w(TAG, "Android STT Fatal Error ($error): $errorMessage")

        if (error == AndroidSpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
            error == AndroidSpeechRecognizer.ERROR_CLIENT
        ) {
            resetRecognizer()
        }

        onError(errorMessage)
    }

    override fun onReadyForSpeech(params: Bundle?) {
        Log.i(TAG, "SpeechRecognizer is ready for user speech.")
    }

    override fun onBeginningOfSpeech() {
        Log.d(TAG, "User began speaking.")
        mainHandler.removeCallbacks(watchdogRunnable)
        mainHandler.postDelayed(watchdogRunnable, LISTENING_WATCHDOG_MS)
    }

    override fun onRmsChanged(rmsdB: Float) {
        val normalizedRms = if (rmsdB < 0) 0f else rmsdB
        onRmsChangedCallback?.invoke(normalizedRms)
    }

    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {
        Log.d(TAG, "User finished speaking.")
    }
    override fun onEvent(eventType: Int, params: Bundle?) {}

    fun release() {
        cancelListening()
        whisperRecognizer?.release()
        whisperRecognizer = null
        resetRecognizer()
    }
}
