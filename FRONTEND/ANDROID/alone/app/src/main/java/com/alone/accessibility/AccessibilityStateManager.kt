package com.alone.accessibility

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages runtime accessibility state detection, smart voice confirmation,
 * and the user-facing transition to Android Accessibility Settings.
 *
 * Android Security Compliance:
 * - NEVER programmatically modifies secure settings.
 * - NEVER uses root, hidden APIs, or silent enablement.
 * - Leaves all enable/disable controls strictly under user & Android OS authority.
 */
class AccessibilityStateManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "AccessibilityStateMgr"

        const val PROMPT_REQUEST_ACCESSIBILITY =
            "I need Accessibility permission to complete this task. Say 'Move on' to continue."

        const val PROMPT_CONFIRMATION_UNCLEAR =
            "I didn't understand. Should I open Accessibility Settings so you can enable it?"

        const val PROMPT_ACCESSIBILITY_ENABLED =
            "Accessibility is enabled. I'll continue the task."

        const val PROMPT_POST_TASK_OFFER =
            "The task is complete. Accessibility is no longer required. Would you like me to open Accessibility settings?"

        private val CONFIRMATION_PHRASES = setOf(
            "move on", "enable it", "continue", "go ahead", "proceed",
            "yes", "allow it", "turn it on", "let's continue", "sure",
            "ok", "okay", "do it", "yes please", "enable", "open settings"
        )

        private val CANCELLATION_PHRASES = setOf(
            "no", "cancel", "stop", "not now", "don't enable it",
            "forget it", "no thanks", "abort", "leave it", "don't",
            "do not", "never mind", "dismiss"
        )

        @Volatile
        private var instance: AccessibilityStateManager? = null

        fun getInstance(context: Context): AccessibilityStateManager {
            return instance ?: synchronized(this) {
                instance ?: AccessibilityStateManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val _requestState = MutableStateFlow(AccessibilityRequestState.NONE)
    val requestState: StateFlow<AccessibilityRequestState> = _requestState.asStateFlow()

    private val _serviceState = MutableStateFlow(
        if (AloneAccessibilityService.isEnabled(context)) AccessibilityState.ENABLED else AccessibilityState.DISABLED
    )
    val serviceState: StateFlow<AccessibilityState> = _serviceState.asStateFlow()

    private val enablementListeners = mutableListOf<() -> Unit>()

    fun addEnablementListener(listener: () -> Unit) {
        synchronized(enablementListeners) {
            enablementListeners.add(listener)
        }
    }

    fun removeEnablementListener(listener: () -> Unit) {
        synchronized(enablementListeners) {
            enablementListeners.remove(listener)
        }
    }

    /**
     * Checks if ALONE's Accessibility Service is currently active and connected.
     */
    fun isAccessibilityServiceEnabled(): Boolean {
        val enabled = AloneAccessibilityService.isEnabled(context)
        _serviceState.value = if (enabled) AccessibilityState.ENABLED else AccessibilityState.DISABLED
        return enabled
    }

    fun isWaitingForConfirmation(): Boolean {
        return _requestState.value == AccessibilityRequestState.WAITING_FOR_CONFIRMATION
    }

    fun isWaitingForEnablement(): Boolean {
        return _requestState.value == AccessibilityRequestState.SETTINGS_OPENED ||
                _requestState.value == AccessibilityRequestState.WAITING_FOR_ENABLE
    }

    /**
     * Analyzes natural voice responses to determine if the user agreed to open Accessibility Settings.
     */
    fun evaluateVoiceConfirmation(input: String): VoiceConfirmationResult {
        val clean = input.lowercase()
            .replace("hey alone", "")
            .replace("alone", "")
            .trim(' ', '.', '!', '?', ',', '\'', '"')

        if (clean.isBlank()) return VoiceConfirmationResult.AMBIGUOUS

        val normalized = clean.replace("'", "")

        // 1. Check CANCELLATION first to prevent negations (e.g. "don't enable it") from matching "enable"
        for (phrase in CANCELLATION_PHRASES) {
            val pNorm = phrase.replace("'", "")
            if (clean == phrase || normalized == pNorm ||
                clean.startsWith("$phrase ") || normalized.startsWith("$pNorm ") ||
                clean.endsWith(" $phrase") || normalized.endsWith(" $pNorm") ||
                clean.contains(" $phrase ") || normalized.contains(" $pNorm ")) {
                return VoiceConfirmationResult.CANCELLED
            }
        }

        // 2. Check CONFIRMATION
        for (phrase in CONFIRMATION_PHRASES) {
            val pNorm = phrase.replace("'", "")
            if (clean == phrase || normalized == pNorm ||
                clean.startsWith("$phrase ") || normalized.startsWith("$pNorm ") ||
                clean.endsWith(" $phrase") || normalized.endsWith(" $pNorm") ||
                clean.contains(" $phrase ") || normalized.contains(" $pNorm ")) {
                return VoiceConfirmationResult.CONFIRMED
            }
        }

        return VoiceConfirmationResult.AMBIGUOUS
    }

    /**
     * Stages an accessibility permission request and delivers TTS explanation to user.
     */
    fun requestUserEnableService(speak: (String) -> Unit) {
        Log.i(TAG, "Requesting user confirmation for Accessibility Service")
        _requestState.value = AccessibilityRequestState.WAITING_FOR_CONFIRMATION
        speak(PROMPT_REQUEST_ACCESSIBILITY)
    }

    /**
     * Called when the user agrees ("Move on"). Opens Android Settings.
     */
    fun onUserConfirmed(context: Context) {
        Log.i(TAG, "User confirmed accessibility request. Opening Android Accessibility Settings.")
        _requestState.value = AccessibilityRequestState.SETTINGS_OPENED
        AloneAccessibilityService.openAccessibilitySettings(context)
        _requestState.value = AccessibilityRequestState.WAITING_FOR_ENABLE
    }

    /**
     * Called when the user cancels or refuses the request.
     */
    fun onUserCancelled() {
        Log.i(TAG, "User cancelled accessibility request.")
        _requestState.value = AccessibilityRequestState.CANCELLED
    }

    /**
     * Called by AloneAccessibilityService upon onServiceConnected().
     */
    fun onServiceConnected(service: AloneAccessibilityService) {
        Log.i(TAG, "AloneAccessibilityService connection detected.")
        _serviceState.value = AccessibilityState.CONNECTED
        _requestState.value = AccessibilityRequestState.ENABLED

        val listenersCopy = synchronized(enablementListeners) { enablementListeners.toList() }
        for (listener in listenersCopy) {
            try {
                listener()
            } catch (e: Exception) {
                Log.e(TAG, "Error notifying enablement listener", e)
            }
        }
    }

    /**
     * Called by AloneAccessibilityService upon onDestroy().
     */
    fun onServiceDisconnected() {
        Log.i(TAG, "AloneAccessibilityService disconnection detected.")
        _serviceState.value = AccessibilityState.DISABLED
    }

    fun resetRequestState() {
        _requestState.value = AccessibilityRequestState.NONE
    }
}
