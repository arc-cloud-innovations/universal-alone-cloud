package com.alone.brain.boundary

import android.content.Context
import android.util.Log
import com.alone.agent.device.DeviceIntelligenceAgent
import com.alone.brain.StructuredIntent
import com.alone.permissions.AlonePermissionManager

enum class ValidationStage {
    SCHEMA,
    SAFETY,
    PERMISSION,
    CAPABILITY,
    PASSED
}

data class ValidationResult(
    val isValid: Boolean,
    val reason: String? = null,
    val stage: ValidationStage = ValidationStage.PASSED
) {
    companion object {
        fun passed() = ValidationResult(isValid = true, stage = ValidationStage.PASSED)
        fun rejected(stage: ValidationStage, reason: String) =
            ValidationResult(isValid = false, stage = stage, reason = reason)
    }
}

/**
 * 15.18 Mistral Action Validation Boundary
 * Validates every AI-proposed intent before it touches any Android component.
 *
 * Pipeline:
 * Schema Validation -> Safety Validation -> Capability Validation -> Permission Validation
 *
 * Rejects:
 * - Unknown / empty action
 * - Arbitrary shell / root commands (adb, sh, su, bash, exec, eval)
 * - Arbitrary code injection
 * - Unauthorized / non-allowlisted actions
 * - Physically unsupported hardware actions
 */
class ActionValidator(
    private val context: Context,
    permissionManager: AlonePermissionManager? = null,
    deviceIntelligenceAgent: DeviceIntelligenceAgent? = null
) {

    private val resolvedPermissionManager: AlonePermissionManager by lazy {
        permissionManager ?: AlonePermissionManager(context)
    }

    private val resolvedDeviceAgent: DeviceIntelligenceAgent by lazy {
        deviceIntelligenceAgent ?: DeviceIntelligenceAgent(context)
    }

    companion object {
        private const val TAG = "ActionValidator"

        private val FORBIDDEN_SHELL_PATTERNS = listOf(
            "adb", "shell", "/system/bin", "su", "sh ", "bash",
            "exec(", "eval(", "rm -rf", "chmod", "chown",
            "cat /data", "setprop", "getprop", "dumpsys"
        )

        internal val ALLOWED_ACTIONS = setOf(
            "OPEN_APPLICATION", "CLOSE_APPLICATION", "SYSTEM_INFO", "BATTERY_INFO",
            "TIME_INFO", "FLASHLIGHT_CONTROL", "ASSISTANT_INFO", "SCREEN_QUERY",
            "SEARCH_WEB", "SYSTEM_NAV", "SCROLL_SCREEN", "DEVICE_CONTROL",
            "SCREEN_CAPABILITIES", "SCREEN_READ", "SCREEN_CONTROL", "APP_DISCOVER",
            "APP_SEARCH", "APP_CONTROL", "SEARCH_FILES", "SEARCH_CONTACTS",
            "SEARCH_CALENDAR", "CREATE_CALENDAR_EVENT", "ANALYZE_SCREEN",
            "CONFIRM_ACTION", "CANCEL_ACTION", "OPEN_RESULT_ITEM", "CALL_CONTACT",
            "ANSWER_QUESTION", "MCP_TOOL", "ALONE_SETTINGS", "YOUTUBE_SEARCH",
            "OPEN_AND_SEARCH",
            "DEVICE_INFO", "STORAGE_INFO", "RAM_INFO", "HARDWARE_FEATURE_CHECK",
            "LIST_APPLICATIONS",
            "OPEN_SETTINGS", "OPEN_WIFI", "OPEN_BLUETOOTH", "OPEN_BATTERY_SETTINGS",
            "WAIT_FOR_APPLICATION", "OBSERVE_SCREEN", "FIND_UI_ELEMENT", "ACTIVATE_UI_ELEMENT",
            "CLICK_UI_ELEMENT", "TYPE_TEXT", "CLEAR_TEXT", "SUBMIT_SEARCH", "SELECT_RESULT",
            "BACK", "HOME", "VERIFY", "VERIFY_SEARCH"
        )
    }

    fun validateIntent(intent: StructuredIntent): ValidationResult {
        // 1. Schema Validation
        val schemaRes = validateSchema(intent)
        if (!schemaRes.isValid) return schemaRes

        // 2. Safety Validation (No shell / root / code injection)
        val safetyRes = validateSafety(intent)
        if (!safetyRes.isValid) return safetyRes

        // 3. Capability Validation (Check hardware / package existence)
        val capabilityRes = validateCapability(intent)
        if (!capabilityRes.isValid) return capabilityRes

        // 4. Permission Validation
        val permissionRes = validatePermission(intent)
        if (!permissionRes.isValid) return permissionRes

        return ValidationResult.passed()
    }

    private fun validateSchema(intent: StructuredIntent): ValidationResult {
        val actionName = intent.intent.trim()
        if (actionName.isEmpty()) {
            return ValidationResult.rejected(ValidationStage.SCHEMA, "Intent action is empty.")
        }
        if (!ALLOWED_ACTIONS.contains(actionName.uppercase())) {
            return ValidationResult.rejected(ValidationStage.SCHEMA, "Unknown or unapproved action: '$actionName'")
        }
        return ValidationResult.passed()
    }

    private fun validateSafety(intent: StructuredIntent): ValidationResult {
        val textToCheck = "${intent.raw_text} ${intent.target ?: ""} ${intent.parameters}"
        val lower = textToCheck.lowercase()

        for (pattern in FORBIDDEN_SHELL_PATTERNS) {
            if (lower.contains(pattern)) {
                Log.e(TAG, "SAFETY VIOLATION: Command contains forbidden shell pattern '$pattern'")
                return ValidationResult.rejected(
                    ValidationStage.SAFETY,
                    "Security violation: shell commands and code execution are strictly blocked."
                )
            }
        }
        return ValidationResult.passed()
    }

    private fun validateCapability(intent: StructuredIntent): ValidationResult {
        // If it's a flashlight action, verify camera flash hardware exists
        if (intent.intent.equals("FLASHLIGHT_CONTROL", ignoreCase = true)) {
            val hw = try {
                resolvedDeviceAgent.checkHardwareFeature("camera")
            } catch (e: Exception) {
                null
            }
            if (hw != null && !hw.available) {
                return ValidationResult.rejected(
                    ValidationStage.CAPABILITY,
                    "Flashlight capability is not available on this device."
                )
            }
        }
        return ValidationResult.passed()
    }

    private fun validatePermission(intent: StructuredIntent): ValidationResult {
        when (intent.intent.uppercase()) {
            "SCREEN_READ", "SCREEN_CONTROL", "APP_CONTROL", "YOUTUBE_SEARCH" -> {
                val isEnabled = try {
                    resolvedPermissionManager.isAccessibilityEnabled()
                } catch (e: Exception) {
                    false
                }
                if (!isEnabled) {
                    return ValidationResult.rejected(
                        ValidationStage.PERMISSION,
                        "Accessibility permission is required to interact with on-screen applications."
                    )
                }
            }
        }
        return ValidationResult.passed()
    }
}
