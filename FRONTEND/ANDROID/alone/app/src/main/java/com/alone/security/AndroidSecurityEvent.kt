package com.alone.security

import com.alone.android.control.AndroidActionRisk

enum class SecurityEventType {
    SENSITIVE_APP_ENTERED,
    SENSITIVE_APP_EXITED,
    ACCESSIBILITY_CONNECTED,
    ACCESSIBILITY_DISCONNECTED,
    ACCESSIBILITY_PAUSED,
    ACCESSIBILITY_RESUMED,
    ACTION_BLOCKED,
    SCREEN_CAPTURE_BLOCKED,
    VISION_BLOCKED,
    AUTOMATION_BLOCKED,
    USER_CONFIRMATION_REQUIRED
}

data class AndroidSecurityEvent(
    val event: SecurityEventType,
    val packageName: String = "redacted",
    val risk: AndroidActionRisk = AndroidActionRisk.LOW_RISK,
    val reason: String,
    val timestamp: Long = System.currentTimeMillis()
)
