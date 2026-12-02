package com.alone.security

import com.alone.accessibility.AccessibilityState

data class AloneSecurityStatus(
    val accessibilityState: AccessibilityState,
    val currentMode: RestrictedMode,
    val currentApplication: String,
    val isAutomationAllowed: Boolean,
    val isScreenUnderstandingAllowed: Boolean,
    val reason: String? = null
) {
    val automationDisplayStatus: String
        get() = if (isAutomationAllowed) "Available" else "Restricted"

    val screenUnderstandingDisplayStatus: String
        get() = if (isScreenUnderstandingAllowed) "Available" else "Restricted"
}
