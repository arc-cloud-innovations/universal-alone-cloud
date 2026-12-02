package com.alone.voice

/**
 * Provider-neutral interface for speech synthesis implementations (Android System TTS, Cloud Neural, Local).
 */
interface VoiceProvider {
    val name: String
    val isInitialized: Boolean

    suspend fun initialize(): VoiceResult

    suspend fun speak(
        text: String,
        language: VoiceLanguage,
        profile: AloneVoiceProfile,
        onAudioEnergy: ((Float) -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    ): VoiceResult

    fun stop()

    fun pause()

    fun resume()

    fun isSpeaking(): Boolean

    fun supports(language: VoiceLanguage): Boolean

    fun release()
}
