package com.alone.control

import java.util.UUID

/**
 * Supported Control Stone 1.0 operational domains.
 */
enum class ControlDomain(val domainName: String) {
    APPLICATION_CONTROL("application_control"),
    DEVICE_CONTROL("device_control"),
    SETTINGS_CONTROL("settings_control"),
    MEDIA_CONTROL("media_control"),
    COMMUNICATION_CONTROL("communication_control"),
    NAVIGATION_CONTROL("navigation_control"),
    FILE_CONTROL("file_control")
}

/**
 * Target Android application metadata.
 */
data class AppTarget(
    val name: String,
    val packageName: String
)

/**
 * Normalized task representation dispatched to Control Stone 1.0.
 */
data class ControlTask(
    val taskId: String = UUID.randomUUID().toString(),
    val domain: String = "application_control",
    val application: AppTarget = AppTarget("YouTube", "com.google.android.youtube"),
    val operation: String = "search_and_play",
    val intent: String = operation,
    val parameters: Map<String, String> = emptyMap(),
    val rawCommand: String = "",
    val requiresObservation: Boolean = true,
    val requiresVerification: Boolean = true,
    val confirmationRequired: Boolean = false,
    val timeoutMs: Long = 30000L
) {
    fun getStringParam(key: String, default: String = ""): String {
        return parameters[key] ?: default
    }
}
