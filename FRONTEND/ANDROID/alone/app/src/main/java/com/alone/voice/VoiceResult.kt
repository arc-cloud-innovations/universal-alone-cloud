package com.alone.voice

/**
 * Standard error codes for voice synthesis and playback operations.
 */
enum class VoiceErrorCode {
    VOICE_INITIALIZATION_FAILED,
    VOICE_LANGUAGE_UNAVAILABLE,
    VOICE_PROVIDER_UNAVAILABLE,
    VOICE_PLAYBACK_FAILED,
    VOICE_INTERRUPTED,
    VOICE_NOT_CONFIGURED
}

/**
 * Standard result type for voice operations.
 */
sealed class VoiceResult {
    data class Success(val message: String = "OK") : VoiceResult()

    data class Error(
        val code: VoiceErrorCode,
        val message: String,
        val cause: Throwable? = null
    ) : VoiceResult()

    val isSuccess: Boolean get() = this is Success
    val isError: Boolean get() = this is Error
}
