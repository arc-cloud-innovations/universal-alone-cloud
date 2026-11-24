package com.alone.naturallanguage.models

/**
 * Structured execution plan produced by the ActionPlanner.
 */
data class ActionPlan(
    val planId: String = "plan_${System.currentTimeMillis()}",
    val goal: String,
    val steps: List<ActionStep>,
    val targetApp: String? = null,
    val targetQuery: String? = null,
    val requiresScreenObservation: Boolean = false,
    val maxRetries: Int = 3,
    val timeoutMs: Long = 20000L
)
