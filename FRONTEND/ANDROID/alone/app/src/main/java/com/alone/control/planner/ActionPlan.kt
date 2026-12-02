package com.alone.control.planner

import com.alone.control.capabilities.CapabilityType
import java.util.UUID

/**
 * Standard Android action primitives supported by Control Stone 1.0.
 */
enum class ActionType {
    OPEN_APPLICATION,
    CLOSE_APPLICATION,
    CLICK,
    CLICK_ELEMENT,
    LONG_CLICK,
    TYPE_TEXT,
    INPUT_TEXT,
    CLEAR_TEXT,
    SUBMIT_SEARCH,
    SCROLL,
    SWIPE,
    BACK,
    HOME,
    RECENTS,
    WAIT,
    WAIT_FOR_ELEMENT,
    FIND_ELEMENT,
    OBSERVE,
    OBSERVE_SCREEN,
    READ_TEXT,
    SELECT_ELEMENT,
    SELECT_RESULT,
    OPEN_URL,
    VERIFY_STATE,
    VERIFY_PLAYBACK
}

/**
 * Single executable action step in an ActionPlan.
 */
data class Action(
    val id: String = UUID.randomUUID().toString(),
    val type: ActionType,
    val target: String = "",
    val parameters: Map<String, String> = emptyMap(),
    val expectedState: String? = null,
    val timeoutMs: Long = 10000L,
    val optional: Boolean = false,
    val requiredCapability: CapabilityType = defaultCapabilityFor(type)
) {
    companion object {
        fun defaultCapabilityFor(type: ActionType): CapabilityType {
            return when (type) {
                ActionType.OPEN_APPLICATION, ActionType.CLOSE_APPLICATION, ActionType.OPEN_URL -> CapabilityType.INTENT
                ActionType.WAIT, ActionType.VERIFY_STATE -> CapabilityType.NATIVE_ANDROID_API
                ActionType.HOME, ActionType.BACK, ActionType.RECENTS -> CapabilityType.ACCESSIBILITY
                else -> CapabilityType.ACCESSIBILITY
            }
        }
    }

    fun getString(key: String, default: String = ""): String = parameters[key] ?: default
}

/**
 * Executable plan produced by a ControlAgent.
 */
data class ActionPlan(
    val planId: String = UUID.randomUUID().toString(),
    val taskId: String,
    val actions: List<Action> = emptyList(),
    val estimatedDurationMs: Long = 15000L,
    val metadata: Map<String, Any> = emptyMap()
) {
    /**
     * Union of capabilities required by all active actions in this plan.
     */
    fun requiredCapabilities(): Set<CapabilityType> {
        return actions.filter { !it.optional }.map { it.requiredCapability }.toSet()
    }

    /**
     * Determines whether this task actually requires Android AccessibilityService.
     */
    fun requiresAccessibility(): Boolean {
        return requiredCapabilities().contains(CapabilityType.ACCESSIBILITY)
    }
}
