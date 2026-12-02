package com.alone.brain

import com.alone.actions.ActionRegistry
import com.alone.assistant.AssistantSession
import android.util.Log

data class ActionPlan(
    val intent: StructuredIntent,
    val isAllowed: Boolean,
    val reason: String = ""
)

class CommandPlanner(private val registry: ActionRegistry) {

    companion object {
        private const val TAG = "CommandPlanner"
    }

    fun plan(intent: StructuredIntent, session: AssistantSession): ActionPlan {
        if (intent.intent == "UNKNOWN") {
            return ActionPlan(
                intent = intent,
                isAllowed = false,
                reason = "I don't know how to do that yet."
            )
        }

        // Security check: Action must be registered
        if (!registry.isRegistered(intent.intent)) {
            Log.w(TAG, "Security Alert: Action '${intent.intent}' is not registered.")
            return ActionPlan(
                intent = intent,
                isAllowed = false,
                reason = "Action '${intent.intent}' is denied by security policy."
            )
        }

        // Lock screen evaluation (Section 12: Lock-screen requirement)
        if (session.isDeviceLocked) {
            val safeLockedActions = setOf(
                "SYSTEM_INFO", "BATTERY_INFO", "TIME_INFO", "FLASHLIGHT_CONTROL", "ASSISTANT_INFO",
                "LIST_APPLICATIONS", "DEVICE_INFO", "STORAGE_INFO", "RAM_INFO"
            )
            if (intent.intent !in safeLockedActions) {
                Log.w(TAG, "Device is locked. Action '${intent.intent}' requires unlock.")
                return ActionPlan(
                    intent = intent,
                    isAllowed = false,
                    reason = "Please unlock your phone first."
                )
            }
        }

        // Check confirmation requirement
        if (intent.requires_confirmation) {
            return ActionPlan(
                intent = intent,
                isAllowed = false,
                reason = "This action requires your confirmation."
            )
        }

        return ActionPlan(intent = intent, isAllowed = true)
    }
}
