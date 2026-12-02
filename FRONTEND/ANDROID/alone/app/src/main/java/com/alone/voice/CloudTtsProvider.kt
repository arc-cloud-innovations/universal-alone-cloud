package com.alone.voice

/**
 * Cloud Neural TTS Provider interface and placeholder implementation.
 * Ensures security: API keys are NEVER embedded in the client APK.
 * Connects through the ALONE secure backend when configured.
 */
class CloudTtsProvider : VoiceProvider {

    override val name: String = "CLOUD_NEURAL_TTS"

    @Volatile
    override var isInitialized: Boolean = false
        private set

    override suspend fun initialize(): VoiceResult {
        // Disabled by default until a secure backend proxy endpoint is configured
        isInitialized = false
        return VoiceResult.Error(
            VoiceErrorCode.VOICE_NOT_CONFIGURED,
            "Cloud Neural TTS provider is not configured. Falling back to Android System TTS."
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
            "Cloud TTS endpoint not active."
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
