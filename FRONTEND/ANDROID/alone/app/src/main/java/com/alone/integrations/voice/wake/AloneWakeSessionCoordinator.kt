package com.alone.integrations.voice.wake

/**
 * Coordinates handoff from the ALONE Wake Controller to the existing
 * ALONE voice interaction pipeline (STT, Chat, Mistral, Tools, TTS, Liquid Wave).
 */
interface AloneWakeSessionCoordinator {
    /**
     * Checks if the voice pipeline currently has an active conversation session.
     */
    fun isVoiceSessionActive(): Boolean

    /**
     * Called when the wake event is verified and accepted.
     * Mediates microphone transfer to existing STT and launches the existing voice UI.
     */
    fun startVoiceSession(activation: AloneWakeActivation): Boolean

    /**
     * Called when the voice session has concluded, allowing wake controller
     * to safely resume standby acoustic monitoring.
     */
    fun onSessionFinished()
}
