package com.alone.agent

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService

/**
 * Validates permissions and system state before autonomous execution (Section 4).
 */
class AgentPermissionManager(private val context: Context? = null) {

    fun canExecuteAction(action: String, isHighRisk: Boolean, autonomyLevel: AgentAutonomyLevel): Boolean {
        // Chat only disallows actions
        if (autonomyLevel == AgentAutonomyLevel.LEVEL_0) return false

        // High risk requires explicit confirmation at Level 4
        if (isHighRisk && autonomyLevel == AgentAutonomyLevel.LEVEL_4) return false

        return true
    }

    fun isAccessibilityReady(): Boolean {
        return context?.let { AloneAccessibilityService.isEnabled(it) } ?: false
    }
}
