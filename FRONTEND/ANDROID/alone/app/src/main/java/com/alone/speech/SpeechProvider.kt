package com.alone.speech

/**
 * Universal speech provider abstraction for ALONE Assistant.
 * Coordinates speech synthesis, language validation, and audio energy telemetry.
 */
interface SpeechProvider {
    val name: String
    val isInitialized: Boolean

    /**
     * Checks if the TTS engine has voice/locale data installed for the given BCP-47 language tag.
     */
    fun isLanguageSupported(languageTag: String): Boolean

    /**
     * Speaks the given text using the voice matching [languageTag].
     */
    fun speak(
        text: String,
        languageTag: String,
        onAudioEnergy: ((Float) -> Unit)? = null,
        onDone: () -> Unit,
        onError: (Throwable) -> Unit
    )

    /**
     * Halts all active and pending speech immediately.
     */
    fun stop()

    /**
     * Releases speech resources.
     */
    fun release()
}
