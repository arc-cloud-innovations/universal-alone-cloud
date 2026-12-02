package com.alone.assistant.digital

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.alone.voice.SpeechToTextEngine
import java.util.Locale

/**
 * Native Android SpeechRecognizer implementation of SpeechToTextEngine.
 * Emits real-time partial transcription and live RMS microphone levels for
 * the ALONE Digital AI Assistant's audio-reactive orb and streaming text display.
 */
class AndroidSpeechRecognizerEngine(private val context: Context) : SpeechToTextEngine {

    companion object {
        private const val TAG = "AloneAndroidSTT"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    @Volatile
    private var listening: Boolean = false

    private var onResultCb: ((String) -> Unit)? = null
    private var onPartialCb: ((String) -> Unit)? = null
    private var onRmsCb: ((Float) -> Unit)? = null
    private var onErrorCb: ((String) -> Unit)? = null
    private var lastPartialText: String = ""

    override fun startListening(
        onResult: (String) -> Unit,
        onPartialResult: ((String) -> Unit)?,
        onRmsChanged: ((Float) -> Unit)?,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    onError("Speech recognition service is unavailable on this device.")
                    return@post
                }

                destroyRecognizerInternal()
                lastPartialText = ""
                onResultCb = onResult
                onPartialCb = onPartialResult
                onRmsCb = onRmsChanged
                onErrorCb = onError

                val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        listening = true
                        Log.d(TAG, "Microphone ready for speech")
                    }

                    override fun onBeginningOfSpeech() {
                        listening = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Normalize typical Android rmsdB (-2f .. 10f) to 0f .. 1f
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        onRmsCb?.invoke(normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        listening = false
                        onRmsCb?.invoke(0f)
                    }

                    override fun onError(error: Int) {
                        listening = false
                        onRmsCb?.invoke(0f)
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            if (lastPartialText.isNotBlank()) {
                                val fallback = lastPartialText.trim()
                                lastPartialText = ""
                                onResultCb?.invoke(fallback)
                                return
                            }
                        }
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error"
                            SpeechRecognizer.ERROR_CLIENT -> "Recognition cancelled"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network speech error"
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — tap mic to try again"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer busy, please tap mic again"
                            SpeechRecognizer.ERROR_SERVER -> "Speech server error"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
                            else -> "Speech error ($error)"
                        }
                        Log.w(TAG, "SpeechRecognizer error=$error ($msg)")
                        onErrorCb?.invoke(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        listening = false
                        onRmsCb?.invoke(0f)
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val finalText = matches?.firstOrNull()?.trim().orEmpty().ifBlank { lastPartialText.trim() }
                        lastPartialText = ""
                        if (finalText.isNotBlank()) {
                            onResultCb?.invoke(finalText)
                        } else {
                            onErrorCb?.invoke("Didn't catch that — tap mic to try again")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotBlank()) {
                            lastPartialText = partial
                            onPartialCb?.invoke(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
                }

                listening = true
                recognizer.startListening(intent)
            } catch (e: Exception) {
                listening = false
                Log.e(TAG, "Failed to start Android SpeechRecognizer: ${e.message}", e)
                onError("Could not start microphone: ${e.message}")
            }
        }
    }

    override fun stopListening() {
        mainHandler.post {
            try {
                listening = false
                speechRecognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "stopListening warning: ${e.message}")
            }
        }
    }

    override fun cancel() {
        mainHandler.post {
            listening = false
            lastPartialText = ""
            try {
                speechRecognizer?.cancel()
            } catch (_: Exception) {}
            onRmsCb?.invoke(0f)
        }
    }

    override fun isListening(): Boolean = listening

    override fun release() {
        mainHandler.post {
            destroyRecognizerInternal()
        }
    }

    private fun destroyRecognizerInternal() {
        listening = false
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }
}
