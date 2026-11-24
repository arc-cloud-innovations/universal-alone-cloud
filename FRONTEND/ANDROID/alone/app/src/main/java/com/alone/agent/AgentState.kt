package com.alone.agent

/**
 * Android representation of active agent execution state (Section 5).
 */
data class AgentState(
    val taskId: String,
    val goal: String,
    val status: AgentTaskStatus,
    val currentStepIndex: Int,
    val totalSteps: Int,
    val lastObservation: String? = null,
    val isWaitingConfirmation: Boolean = false,
    val confirmationPrompt: String? = null
)
