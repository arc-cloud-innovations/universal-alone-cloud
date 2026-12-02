package com.alone.speech

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionService
import android.util.Log

/**
 * System-level RecognitionService for ALONE.
 *
 * Required by Android to register ALONE as a complete Digital Assistant app.
 * Powered by on-device Whisper.cpp AI speech recognition.
 */
class AloneRecognitionService : RecognitionService() {

    companion object {
        private const val TAG = "AloneRecognitionService"
    }

    private var whisperRecognizer: WhisperSpeechRecognizer? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "AloneRecognitionService created.")
    }

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        Log.i(TAG, "onStartListening requested by system.")
        if (listener == null) return

        whisperRecognizer?.release()
        whisperRecognizer = WhisperSpeechRecognizer(
            context = this,
            onResult = { text ->
                val bundle = Bundle().apply {
                    putStringArrayList(
                        android.speech.SpeechRecognizer.RESULTS_RECOGNITION,
                        arrayListOf(text)
                    )
                }
                listener.results(bundle)
            },
            onPartialResult = { partial ->
                val bundle = Bundle().apply {
                    putStringArrayList(
                        android.speech.SpeechRecognizer.RESULTS_RECOGNITION,
                        arrayListOf(partial)
                    )
                }
                listener.partialResults(bundle)
            },
            onRmsChanged = { rms ->
                listener.rmsChanged(rms)
            },
            onError = { errorMsg ->
                Log.w(TAG, "Recognition error: $errorMsg")
                listener.error(android.speech.SpeechRecognizer.ERROR_NO_MATCH)
            }
        )

        listener.readyForSpeech(Bundle())
        whisperRecognizer?.startListening()
    }

    override fun onStopListening(listener: Callback?) {
        Log.i(TAG, "onStopListening requested.")
        whisperRecognizer?.stopListening()
    }

    override fun onCancel(listener: Callback?) {
        Log.i(TAG, "onCancel requested.")
        whisperRecognizer?.cancelListening()
    }

    override fun onDestroy() {
        super.onDestroy()
        whisperRecognizer?.release()
        whisperRecognizer = null
        Log.i(TAG, "AloneRecognitionService destroyed.")
    }
}
