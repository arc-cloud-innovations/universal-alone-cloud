package com.alone.stone

import android.content.Context
import com.alone.android.control.AndroidAction
import com.alone.android.control.AndroidActionRisk
import com.alone.android.control.AndroidCapability
import com.alone.android.control.AndroidCapabilityPolicy
import com.alone.security.RestrictedMode
import com.alone.security.RestrictedModeManager
import com.alone.security.SensitiveActionPolicy
import com.alone.security.SensitiveAppDetector

data class AndroidToolDecision(
    val allowed: Boolean,
    val reason: String,
    val requiresConfirmation: Boolean,
    val selectedCapability: AndroidCapability
)

/**
 * Pre-execution gatekeeper for Stone tools targeting Android.
 * Priority:
 * Android Platform Rules -> Application Security Policy -> ALONE Security Policy -> User Authorization -> Stone Planning -> Tool Execution
 *
 * Strict Rule: Stone's AI reasoning must NEVER override a higher-level security policy.
 */
class StoneAndroidToolPolicy(
    private val context: Context,
    private val sensitiveAppDetector: SensitiveAppDetector = SensitiveAppDetector.getInstance(context),
    private val restrictedModeManager: RestrictedModeManager = RestrictedModeManager.getInstance(context),
    private val capabilityPolicy: AndroidCapabilityPolicy = AndroidCapabilityPolicy(context),
    private val sensitiveActionPolicy: SensitiveActionPolicy = SensitiveActionPolicy()
) {

    fun evaluateToolExecution(
        action: AndroidAction,
        currentForegroundPkg: String
    ): AndroidToolDecision {
        val isSensitive = sensitiveAppDetector.isSensitive(currentForegroundPkg)
        val isRestricted = restrictedModeManager.currentMode == RestrictedMode.SENSITIVE_APP || isSensitive

        // 1. Evaluate intrinsic action risk
        val evaluatedRisk = sensitiveActionPolicy.evaluateActionRisk(action, isRestricted)
        if (evaluatedRisk == AndroidActionRisk.BLOCKED) {
            return AndroidToolDecision(
                allowed = false,
                reason = "Action '${action.name}' is strictly blocked by security policy for financial/privacy protection.",
                requiresConfirmation = false,
                selectedCapability = AndroidCapability.NONE
            )
        }

        // 2. Evaluate sensitive app context
        if (isRestricted) {
            val isSafeLaunch = action.name.equals("OPEN_APP", true) || action.name.equals("LAUNCH", true)
            if (!isSafeLaunch) {
                return AndroidToolDecision(
                    allowed = false,
                    reason = "ALONE has restricted automation inside sensitive application '$currentForegroundPkg'.",
                    requiresConfirmation = false,
                    selectedCapability = AndroidCapability.NONE
                )
            }
        }

        // 3. Resolve capability (API-first)
        val capability = capabilityPolicy.selectCapability(action, currentForegroundPkg)
        if (capability == AndroidCapability.NONE) {
            return AndroidToolDecision(
                allowed = false,
                reason = "No permitted Android capability can execute action '${action.name}' in current environment.",
                requiresConfirmation = false,
                selectedCapability = AndroidCapability.NONE
            )
        }

        val requiresConfirmation = evaluatedRisk == AndroidActionRisk.HIGH_IMPACT || evaluatedRisk == AndroidActionRisk.SIDE_EFFECT
        return AndroidToolDecision(
            allowed = true,
            reason = "Action approved via capability $capability",
            requiresConfirmation = requiresConfirmation,
            selectedCapability = capability
        )
    }
}
