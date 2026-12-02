package com.alone.speech

import android.content.Context
import com.alone.voice.SpeechPriority
import com.alone.voice.VoiceManager

interface TtsManagerInterface {
    fun speak(
        text: String,
        onAudioEnergy: ((Float) -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    )
    fun stop()
    val isSpeaking: Boolean
    fun release()
}

/**
 * High-level Text-To-Speech Manager.
 * Delegates to the unified VoiceManager architecture for multilingual English + Telugu
 * synthesis and liquid visualizer energy reactivity.
 */
class AloneTtsManager(
    private val context: Context,
    private var ttsEngine: TextToSpeech? = null
) : TtsManagerInterface {

    private val voiceManager = VoiceManager.getInstance(context)

    override val isSpeaking: Boolean
        get() = voiceManager.isSpeaking()

    override fun speak(
        text: String,
        onAudioEnergy: ((Float) -> Unit)?,
        onComplete: (() -> Unit)?
    ) {
        voiceManager.speak(
            text = text,
            priority = SpeechPriority.USER_INTERACTION,
            onAudioEnergy = onAudioEnergy,
            onComplete = onComplete
        )
    }

    override fun stop() {
        voiceManager.stop()
    }

    override fun release() {
        voiceManager.stop()
    }
}
