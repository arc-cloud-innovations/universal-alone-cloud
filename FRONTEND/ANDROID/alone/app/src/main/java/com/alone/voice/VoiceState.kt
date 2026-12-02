package com.alone.voice

/**
 * Explicit states of the ALONE Voice Synthesis and Playback system.
 */
enum class VoiceState {
    IDLE,
    INITIALIZING,
    PREPARING,
    SPEAKING,
    PAUSED,
    STOPPING,
    ERROR;

    val isSpeaking: Boolean get() = this == SPEAKING
    val isBusy: Boolean get() = this in listOf(INITIALIZING, PREPARING, SPEAKING, PAUSED, STOPPING)
}
