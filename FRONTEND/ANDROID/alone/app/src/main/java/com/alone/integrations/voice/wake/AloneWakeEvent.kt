package com.alone.integrations.voice.wake

/**
 * Origin source of a wake detection event.
 */
enum class WakeSource {
    HARDWARE_HOTWORD,
    LOCAL_KEYWORD_SPOTTER,
    TEST
}

/**
 * Standardized activation event emitted when keyword spotting recognizes "ALONE".
 */
data class AloneWakeActivation(
    val eventId: String,
    val detectedAtMillis: Long,
    val source: WakeSource,
    val keyword: String = "ALONE",
    val confidence: Float? = null,
    val modelVersion: String? = null
)

/**
 * Lifecycle and state events emitted by AloneWakeController.
 */
sealed class AloneWakeEvent {
    data class StateChanged(val oldState: AloneWakeState, val newState: AloneWakeState) : AloneWakeEvent()
    data class ActivationTriggered(val activation: AloneWakeActivation) : AloneWakeEvent()
    data class ActivationRejected(val reason: String, val activation: AloneWakeActivation) : AloneWakeEvent()
    data class SessionStarted(val eventId: String) : AloneWakeEvent()
    data class SessionEnded(val eventId: String) : AloneWakeEvent()
    data class ErrorOccurred(val error: AloneWakeError) : AloneWakeEvent()
}
