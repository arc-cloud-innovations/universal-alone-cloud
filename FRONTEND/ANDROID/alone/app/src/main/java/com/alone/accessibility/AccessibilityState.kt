package com.alone.accessibility

/**
 * Observable runtime states for ALONE's Accessibility Service.
 */
enum class AccessibilityState {
    DISABLED,
    ENABLED,
    CONNECTED,
    CHECKING,
    PAUSED_FOR_SENSITIVE_APP,
    ERROR,
    UNKNOWN
}

/**
 * State machine representing user permission negotiation flow for AccessibilityService.
 */
enum class AccessibilityRequestState {
    NONE,
    WAITING_FOR_CONFIRMATION,
    SETTINGS_OPENED,
    WAITING_FOR_ENABLE,
    ENABLED,
    CANCELLED
}

/**
 * Natural voice recognition outcome for user confirmation queries.
 */
enum class VoiceConfirmationResult {
    CONFIRMED,
    CANCELLED,
    AMBIGUOUS
}
