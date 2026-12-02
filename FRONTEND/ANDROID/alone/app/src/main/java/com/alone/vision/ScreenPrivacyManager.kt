package com.alone.vision

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Android client-side privacy guard (Sections 25 & 26).
 * Redacts passwords, PINs, OTPs, and sensitive inputs before transmission to assistant models.
 */
object ScreenPrivacyManager {

    private val SENSITIVE_KEYWORDS = listOf(
        "password", "pwd", "pin", "otp", "secret", "token", "auth",
        "credit_card", "card_number", "cvv", "ssn", "passcode"
    )

    fun isSensitiveNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return true

        val className = node.className?.toString()?.lowercase() ?: ""
        if (className.contains("password")) return true

        val resId = node.viewIdResourceName?.lowercase() ?: ""
        if (SENSITIVE_KEYWORDS.any { resId.contains(it) }) return true

        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        if (SENSITIVE_KEYWORDS.any { desc.contains(it) }) return true

        return false
    }

    fun sanitizeText(node: AccessibilityNodeInfo, originalText: String?): String? {
        if (isSensitiveNode(node)) {
            return "[REDACTED]"
        }
        return originalText
    }
}
