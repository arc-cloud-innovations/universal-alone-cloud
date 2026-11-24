package com.alone.device

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService

/**
 * Manages device permissions and authorization boundaries for ALONE (Section 28, 29).
 */
class DevicePermissionManager(private val context: Context) {

    @Volatile
    var authorizationState: AuthorizationState = AuthorizationState()

    fun isActionAuthorized(action: DeviceAction): Boolean {
        if (!authorizationState.deviceControlEnabled) return false

        when (action.risk) {
            RiskLevel.READ_ONLY -> return true
            RiskLevel.LOW_RISK, RiskLevel.REVERSIBLE -> return true
            RiskLevel.SIDE_EFFECT -> return authorizationState.autonomousActionsEnabled
            RiskLevel.SENSITIVE, RiskLevel.HIGH_IMPACT, RiskLevel.IRREVERSIBLE -> {
                // Must be confirmed explicitly by user
                return !action.requiresConfirmation
            }
        }
    }

    fun isAccessibilityGranted(): Boolean {
        return AloneAccessibilityService.isEnabled(context)
    }

    fun openAccessibilitySettings() {
        AloneAccessibilityService.openAccessibilitySettings(context)
    }
}
