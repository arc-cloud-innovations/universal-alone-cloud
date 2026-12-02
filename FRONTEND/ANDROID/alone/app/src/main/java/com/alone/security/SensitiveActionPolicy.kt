package com.alone.security

import com.alone.android.control.AndroidAction
import com.alone.android.control.AndroidActionRisk

/**
 * Enforces action-level safety policies.
 * Guarantees that financial transactions, PIN entry, OTP extraction, and credential modifications
 * are unconditionally blocked from automated execution.
 */
class SensitiveActionPolicy {

    companion object {
        private val BLOCKED_ACTION_PATTERNS = listOf(
            "transfer", "send_money", "pay", "enter_pin", "submit_payment",
            "read_otp", "extract_otp", "enter_password", "card_number", "cvv"
        )
    }

    fun evaluateActionRisk(action: AndroidAction, isSensitiveAppActive: Boolean): AndroidActionRisk {
        val name = action.name.lowercase()
        val target = (action.target ?: "").lowercase()

        // 1. Critical blocked actions
        if (BLOCKED_ACTION_PATTERNS.any { name.contains(it) || target.contains(it) }) {
            return AndroidActionRisk.BLOCKED
        }

        // 2. Sensitive app context blocks all UI manipulation
        if (isSensitiveAppActive) {
            val isSafeLaunch = name.contains("open_app") || name.contains("launch")
            return if (isSafeLaunch) {
                AndroidActionRisk.LOW_RISK
            } else {
                AndroidActionRisk.BLOCKED
            }
        }

        return action.risk
    }

    fun isActionPermitted(action: AndroidAction, isSensitiveAppActive: Boolean): Boolean {
        val risk = evaluateActionRisk(action, isSensitiveAppActive)
        return risk != AndroidActionRisk.BLOCKED
    }
}
