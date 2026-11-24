package com.alone.assistant

/**
 * Explicit operational states for the ALONE Assistant State Machine:
 *
 * DISABLED -> STARTING -> STANDBY <-> AWAKE -> LISTENING -> PROCESSING -> RESPONDING -> SESSION/TIMEOUT -> STANDBY
 */
enum class AssistantState {
    // Primary State Machine States (as specified in architecture)
    DISABLED,
    STARTING,
    STANDBY,
    AWAKE,
    LISTENING,
    PROCESSING,
    RESPONDING,
    TIMEOUT,
    ERROR,

    // Aliases & Sub-states for backward compatibility with UI visualizers, tools & legacy references
    IDLE,
    ALONE_IDLE,
    ALONE_DISABLED,
    ALONE_SETUP_REQUIRED,
    ALONE_ENABLED,
    ALONE_LISTENING,
    ALONE_AWAKE,
    ALONE_PROCESSING,
    ALONE_SPEAKING,
    ALONE_ERROR,
    LISTENING_FOR_WAKE_WORD,
    WAKE_DETECTED,
    ACTIVATING,
    ASSISTANT_ACTIVATED,
    THINKING,
    PLANNING,
    EXECUTING,
    TOOL_EXECUTION,
    OBSERVING,
    VERIFYING,
    SPEAKING,
    DISMISSING,
    COMPLETED,
    COOLDOWN;

    val isStandby: Boolean
        get() = this == STANDBY || this == IDLE || this == ALONE_IDLE || this == ALONE_ENABLED || this == LISTENING_FOR_WAKE_WORD

    val isAwake: Boolean
        get() = this == AWAKE || this == ALONE_AWAKE || this == WAKE_DETECTED || this == ACTIVATING || this == ASSISTANT_ACTIVATED

    val isListening: Boolean
        get() = this == LISTENING || this == ALONE_LISTENING

    val isProcessing: Boolean
        get() = this == PROCESSING || this == ALONE_PROCESSING || this == THINKING || this == PLANNING || this == EXECUTING

    val isResponding: Boolean
        get() = this == RESPONDING || this == ALONE_SPEAKING || this == SPEAKING
}

