package com.alone.security

import android.content.Context

/**
 * Screen privacy policy enforcing restrictions on capture, reading, vision, and extraction.
 */
interface SecureScreenPolicy {
    fun canCaptureScreen(packageName: String): Boolean
    fun canReadScreen(packageName: String): Boolean
    fun canUseVision(packageName: String): Boolean
    fun canExtractText(packageName: String): Boolean
}

class DefaultSecureScreenPolicy(
    private val context: Context,
    private val sensitiveAppDetector: SensitiveAppDetector = SensitiveAppDetector.getInstance(context),
    private val restrictedModeManager: RestrictedModeManager = RestrictedModeManager.getInstance(context)
) : SecureScreenPolicy {

    override fun canCaptureScreen(packageName: String): Boolean {
        if (restrictedModeManager.currentMode == RestrictedMode.SENSITIVE_APP) return false
        if (sensitiveAppDetector.isSensitive(packageName)) return false
        val rule = sensitiveAppDetector.getRule(packageName)
        return !rule.restrictScreenReading
    }

    override fun canReadScreen(packageName: String): Boolean {
        if (restrictedModeManager.currentMode == RestrictedMode.SENSITIVE_APP) return false
        if (sensitiveAppDetector.isSensitive(packageName)) return false
        val rule = sensitiveAppDetector.getRule(packageName)
        return !rule.restrictScreenReading
    }

    override fun canUseVision(packageName: String): Boolean {
        if (restrictedModeManager.currentMode == RestrictedMode.SENSITIVE_APP) return false
        if (sensitiveAppDetector.isSensitive(packageName)) return false
        val rule = sensitiveAppDetector.getRule(packageName)
        return !rule.restrictVision
    }

    override fun canExtractText(packageName: String): Boolean {
        if (restrictedModeManager.currentMode == RestrictedMode.SENSITIVE_APP) return false
        if (sensitiveAppDetector.isSensitive(packageName)) return false
        val rule = sensitiveAppDetector.getRule(packageName)
        return !rule.restrictTextExtraction
    }
}
