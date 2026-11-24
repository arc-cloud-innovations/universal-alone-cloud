package com.alone.voice

import android.content.Context
import com.alone.speech.WhisperSpeechRecognizer

/**
 * Whisper.cpp implementation of SpeechToTextEngine.
 * Handles microphone audio recording, voice activity detection (VAD), silence detection,
 * and on-device Whisper neural inference without blocking the Android main thread.
 */
class WhisperEngine(private val context: Context) : SpeechToTextEngine {

    private var recognizer: WhisperSpeechRecognizer? = null

    @Synchronized
    override fun startListening(
        onResult: (String) -> Unit,
        onPartialResult: ((String) -> Unit)?,
        onRmsChanged: ((Float) -> Unit)?,
        onError: (String) -> Unit
    ) {
        VoiceLogger.whisper("Starting Whisper audio capture...")
        cancel()

        recognizer = WhisperSpeechRecognizer(
            context = context,
            onResult = { transcript ->
                VoiceLogger.whisper("Transcription completed: \"$transcript\"")
                onResult(transcript)
            },
            onPartialResult = { partial ->
                VoiceLogger.whisper("Partial transcription: \"$partial\"")
                onPartialResult?.invoke(partial)
            },
            onRmsChanged = { rms ->
                onRmsChanged?.invoke(rms)
            },
            onError = { error ->
                VoiceLogger.error("WHISPER", "Whisper recognition error: $error")
                onError(error)
            }
        ).also { it.startListening() }
    }

    @Synchronized
    override fun stopListening() {
        VoiceLogger.whisper("Stopping Whisper capture...")
        recognizer?.stopListening()
    }

    @Synchronized
    override fun cancel() {
        recognizer?.cancelListening()
        recognizer?.release()
        recognizer = null
    }

    override fun isListening(): Boolean {
        return recognizer?.isListening == true
    }

    @Synchronized
    override fun release() {
        VoiceLogger.whisper("Releasing Whisper engine...")
        cancel()
    }
}
