package com.alone.voice

/**
 * Replaceable abstraction for Speech-to-Text engines in ALONE.
 * Keeps the assistant decoupled from any single STT implementation.
 */
interface SpeechToTextEngine {

    /**
     * Starts listening for audio and transcribing speech.
     */
    fun startListening(
        onResult: (String) -> Unit,
        onPartialResult: ((String) -> Unit)? = null,
        onRmsChanged: ((Float) -> Unit)? = null,
        onError: (String) -> Unit
    )

    /**
     * Gracefully stops recording and returns final transcription.
     */
    fun stopListening()

    /**
     * Immediately cancels the active audio recording without emitting results.
     */
    fun cancel()

    /**
     * Returns true if audio recording or inference is actively running.
     */
    fun isListening(): Boolean

    /**
     * Releases underlying audio buffers and neural model resources.
     */
    fun release()
}
