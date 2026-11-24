package com.alone.device

import android.graphics.Rect

/**
 * Semantic UI Element extracted from Android's Accessibility Tree (Section 11).
 * Consumed by Stone Vision 4.0 and Agent 5.0.
 */
data class AloneUIElement(
    val id: String?,
    val text: String?,
    val contentDescription: String?,
    val className: String?,
    val packageName: String?,
    val resourceId: String?,
    val bounds: Rect,
    val clickable: Boolean,
    val editable: Boolean,
    val enabled: Boolean,
    val selected: Boolean,
    val focused: Boolean,
    val scrollable: Boolean
)

/**
 * Risk classification for Android device actions (Section 28).
 */
enum class RiskLevel {
    READ_ONLY,
    LOW_RISK,
    REVERSIBLE,
    SIDE_EFFECT,
    SENSITIVE,
    HIGH_IMPACT,
    IRREVERSIBLE
}

/**
 * Supported Device Action Types (Section 14).
 */
enum class DeviceActionType {
    OPEN_APP,
    CLOSE_APP,
    CLICK,
    TYPE,
    SCROLL,
    SWIPE,
    BACK,
    HOME,
    RECENTS,
    READ_SCREEN,
    SET_VOLUME,
    SET_BRIGHTNESS,
    OPEN_SETTINGS,
    OPEN_NOTIFICATIONS,
    TOGGLE_SUPPORTED_SETTING,
    FILE_OPERATION
}

/**
 * Structured Device Action produced by Stone and executed by Android (Section 14).
 */
data class DeviceAction(
    val actionId: String,
    val type: DeviceActionType,
    val target: String? = null,
    val arguments: Map<String, Any?> = emptyMap(),
    val risk: RiskLevel = RiskLevel.LOW_RISK,
    val requiresConfirmation: Boolean = false
)

/**
 * Explicit user authorization state for device control (Section 29).
 */
data class AuthorizationState(
    val deviceControlEnabled: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val voiceEnabled: Boolean = true,
    val screenUnderstandingEnabled: Boolean = true,
    val autonomousActionsEnabled: Boolean = true
)

/**
 * Post-execution observation record (Section 31).
 */
data class DeviceObservation(
    val success: Boolean,
    val currentPackage: String? = null,
    val currentActivity: String? = null,
    val targetFound: Boolean = false,
    val details: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Live Device State snapshot sent selectively to Stone (Section 38).
 */
data class DeviceState(
    val packageName: String? = null,
    val appName: String? = null,
    val batteryLevel: Int? = null,
    val isCharging: Boolean = false,
    val wifiConnected: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val volumeLevel: Int? = null,
    val maxVolume: Int? = null,
    val brightnessLevel: Int? = null,
    val accessibilityActive: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Task Status values for live UI monitoring (Section 36).
 */
enum class TaskStatus {
    CREATED,
    RUNNING,
    WAITING_CONFIRMATION,
    COMPLETED,
    FAILED,
    CANCELLED
}

/**
 * Live multi-step task state for UI observation (Section 36).
 */
data class AloneTaskState(
    val taskId: String,
    val title: String,
    val status: TaskStatus = TaskStatus.CREATED,
    val currentAction: String? = null,
    val progress: Float? = null,
    val requiresConfirmation: Boolean = false
)
