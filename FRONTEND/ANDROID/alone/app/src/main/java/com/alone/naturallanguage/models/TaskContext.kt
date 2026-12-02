package com.alone.naturallanguage.models

/**
 * Task Execution Context — source of truth for response generation.
 */
data class TaskContext(
    val taskId: String = "task_${System.currentTimeMillis()}",
    val userRequest: String,
    val inferredGoal: String,
    val conversationContext: ConversationContext,
    val currentState: TaskState,
    val actionPlan: ActionPlan? = null,
    val currentStepIndex: Int = 0,
    val observations: List<Observation> = emptyList(),
    val toolResults: List<ActionResult> = emptyList(),
    val verificationResults: List<Boolean> = emptyList(),
    val pendingQuestion: String? = null,
    val finalResult: ActionResult? = null
)
