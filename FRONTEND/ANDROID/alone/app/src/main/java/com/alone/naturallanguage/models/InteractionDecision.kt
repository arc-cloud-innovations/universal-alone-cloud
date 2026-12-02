package com.alone.naturallanguage.models

enum class DecisionType {
    ANSWER,
    ASK,
    ACT,
    SEARCH,
    CONTINUE,
    CANCEL,
    MODIFY
}

/**
 * High-level decision produced by DecisionEngine.
 */
data class InteractionDecision(
    val type: DecisionType,
    val goal: UserGoal? = null,
    val directAnswer: String? = null,
    val clarificationQuestion: String? = null,
    val cancellationReason: String? = null,
    val targetApp: String? = null,
    val targetQuery: String? = null
)
