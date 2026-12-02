package com.alone.agent

import java.util.UUID

enum class AgentTaskStatus {
    CREATED,
    PLANNING,
    WAITING_CONFIRMATION,
    EXECUTING,
    OBSERVING,
    VERIFYING,
    RECOVERING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class AgentAutonomyLevel {
    LEVEL_0, // Chat only
    LEVEL_1, // Suggest actions
    LEVEL_2, // Safe read-only
    LEVEL_3, // Reversible actions
    LEVEL_4, // Multi-step autonomous (Default)
    LEVEL_5  // Extended workflows
}

data class AgentStepModel(
    val id: String = "step_${UUID.randomUUID().toString().take(6)}",
    val description: String,
    val action: String,
    val arguments: Map<String, Any?> = emptyMap(),
    val status: String = "pending"
)

data class AgentTask(
    val taskId: String = "task_${UUID.randomUUID().toString().take(8)}",
    val goal: String,
    val status: AgentTaskStatus = AgentTaskStatus.CREATED,
    val autonomyLevel: AgentAutonomyLevel = AgentAutonomyLevel.LEVEL_4,
    val steps: List<AgentStepModel> = emptyList(),
    val currentStepIndex: Int = 0,
    val finalAnswer: String? = null,
    val waitingConfirmation: Boolean = false,
    val confirmationPrompt: String? = null
)
