package com.alone.integrations.voice.wake

/**
 * Valid states for the ALONE single-word wake detection state machine.
 */
enum class AloneWakeState {
    DISABLED,
    INITIALIZING,
    PERMISSION_REQUIRED,
    HARDWARE_STANDBY,
    SOFTWARE_STANDBY,
    WAKE_DETECTED,
    ACTIVATING,
    LISTENING,
    PROCESSING,
    RESPONDING,
    RETURNING_TO_STANDBY,

    // Error & collision states
    MICROPHONE_BUSY,
    HARDWARE_UNAVAILABLE,
    ERROR;

    val isStandby: Boolean
        get() = this == HARDWARE_STANDBY || this == SOFTWARE_STANDBY

    val isCapturingAudio: Boolean
        get() = isStandby || this == LISTENING

    val isWorking: Boolean
        get() = this in setOf(WAKE_DETECTED, ACTIVATING, LISTENING, PROCESSING, RESPONDING, RETURNING_TO_STANDBY)
}
