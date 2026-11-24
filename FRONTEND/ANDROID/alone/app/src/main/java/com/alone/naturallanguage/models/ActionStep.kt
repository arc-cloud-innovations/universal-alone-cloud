package com.alone.naturallanguage.models

import java.util.Locale

/**
 * An individual planned action step within a multi-step task.
 * Implements the normalized ALONE Brain Action Data Contract:
 * action_id, action_type, parameters, status, result, observation, error.
 */
data class ActionStep(
    val stepIndex: Int = 1,
    val toolName: String = "",
    val parameters: Map<String, Any> = emptyMap(),
    val description: String = "",
    val requiresObservation: Boolean = false,
    val verificationStrategy: String? = null,
    val actionId: String = "step-${String.format(Locale.ROOT, "%02d", stepIndex)}",
    val actionType: String = toolName.uppercase(Locale.ROOT),
    var status: String = "pending",
    var result: String? = null,
    var observation: String? = null,
    var error: String? = null
)

typealias PlanStep = ActionStep
