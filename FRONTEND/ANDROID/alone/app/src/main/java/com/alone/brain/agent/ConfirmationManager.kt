package com.alone.brain.agent

import com.alone.brain.tools.RiskClassifier
import com.alone.brain.tools.ToolExecutionResult

data class PendingConfirmation(
    val toolName: String,
    val args: Map<String, Any?>,
    val prompt: String,
    val executeBlock: suspend () -> ToolExecutionResult
)

/**
 * Manages confirmations for HIGH-risk or destructive tools in the ALONE assistant.
 */
class ConfirmationManager {

    var currentPending: PendingConfirmation? = null
        private set

    val hasPendingConfirmation: Boolean
        get() = currentPending != null

    /**
     * Stages an action requiring user confirmation.
     */
    fun stageAction(
        toolName: String,
        args: Map<String, Any?>,
        customPrompt: String? = null,
        executeBlock: suspend () -> ToolExecutionResult
    ): String {
        val prompt = customPrompt ?: RiskClassifier.buildConfirmationPrompt(toolName, args)
        currentPending = PendingConfirmation(
            toolName = toolName,
            args = args,
            prompt = prompt,
            executeBlock = executeBlock
        )
        return prompt
    }

    /**
     * Executes the pending action if the user confirmed.
     */
    suspend fun executeConfirmed(): ToolExecutionResult {
        val pending = currentPending ?: return ToolExecutionResult.failure("No action pending confirmation.")
        currentPending = null
        return try {
            pending.executeBlock()
        } catch (e: Exception) {
            ToolExecutionResult.failure("Execution failed after confirmation: ${e.message}")
        }
    }

    /**
     * Cancels the pending action.
     */
    fun cancelPending(): String {
        val tool = currentPending?.toolName ?: "action"
        currentPending = null
        return "Understood. I cancelled the $tool."
    }

    fun clear() {
        currentPending = null
    }
}
