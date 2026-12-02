package com.alone.voice

import android.content.Context

/**
 * Text-to-Speech Engine for ALONE Assistant.
 * Backward-compatibility wrapper delegating to the unified VoiceManager architecture.
 */
class TextToSpeechEngine(
    private val context: Context,
    private val onReady: (() -> Unit)? = null
) {

    private val voiceManager = VoiceManager.getInstance(context)

    val isInitialized: Boolean
        get() = voiceManager.getActiveProvider().isInitialized

    val isSpeaking: Boolean
        get() = voiceManager.isSpeaking()

    init {
        onReady?.invoke()
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        voiceManager.speak(
            text = text,
            priority = SpeechPriority.USER_INTERACTION,
            onAudioEnergy = null,
            onComplete = onDone
        )
    }

    fun stop() {
        voiceManager.stop()
    }

    fun release() {
        voiceManager.stop()
    }
}
