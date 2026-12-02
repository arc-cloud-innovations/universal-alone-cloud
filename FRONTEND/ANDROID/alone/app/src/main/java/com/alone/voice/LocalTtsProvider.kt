package com.alone.voice

/**
 * On-device Local Neural TTS Provider placeholder.
 * Allows future integration of high-fidelity local on-device neural voice models.
 */
class LocalTtsProvider : VoiceProvider {

    override val name: String = "LOCAL_NEURAL_TTS"

    @Volatile
    override var isInitialized: Boolean = false
        private set

    override suspend fun initialize(): VoiceResult {
        isInitialized = false
        return VoiceResult.Error(
            VoiceErrorCode.VOICE_NOT_CONFIGURED,
            "Local neural voice model is not installed or configured."
        )
    }

    override suspend fun speak(
        text: String,
        language: VoiceLanguage,
        profile: AloneVoiceProfile,
        onAudioEnergy: ((Float) -> Unit)?,
        onComplete: (() -> Unit)?
    ): VoiceResult {
        onComplete?.invoke()
        return VoiceResult.Error(
            VoiceErrorCode.VOICE_NOT_CONFIGURED,
            "Local neural voice model not found."
        )
    }

    override fun stop() {}

    override fun pause() {}

    override fun resume() {}

    override fun isSpeaking(): Boolean = false

    override fun supports(language: VoiceLanguage): Boolean = false

    override fun release() {
        isInitialized = false
    }
}
