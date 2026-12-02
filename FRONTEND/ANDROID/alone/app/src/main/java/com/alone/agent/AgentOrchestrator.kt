package com.alone.agent

import android.content.Context
import com.alone.naturallanguage.ActionPlanner
import com.alone.naturallanguage.models.ActionPlan
import com.alone.naturallanguage.models.ActionResult
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.UserIntent
import com.alone.tools.ToolRegistry
import com.alone.voice.VoiceLogger
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

sealed class AgentExecutionState {
    object Idle : AgentExecutionState()
    data class Planning(val goal: String) : AgentExecutionState()
    data class ExecutingStep(val step: Int, val total: Int, val action: String) : AgentExecutionState()
    data class StepCompleted(
        val step: Int,
        val action: String,
        val status: String,
        val currentApplication: String?,
        val observedState: Map<String, Any?> = emptyMap()
    ) : AgentExecutionState()
    data class Observing(val target: String) : AgentExecutionState()
    data class Verifying(val action: String) : AgentExecutionState()
    data class Completed(val result: ActionResult) : AgentExecutionState()
    data class Failed(val reason: String) : AgentExecutionState()
}

/**
 * Autonomous Agent Orchestrator for ALONE ALONE Brain.
 * Drives the central execution loop:
 * Understand ➔ Plan ➔ Observe ➔ Act ➔ Observe ➔ Verify ➔ Continue/Complete/Fail
 * Enforces timeout boundaries, step limits (max 10), and limited recovery (max 3 attempts/task).
 */
class AgentOrchestrator(
    private val context: Context,
    val toolRegistry: ToolRegistry = ToolRegistry(context),
    val observationEngine: ObservationEngine = ObservationEngine(context),
    val verificationEngine: VerificationEngine = VerificationEngine(context, observationEngine)
) {

    private val taskExecutor = TaskExecutor(toolRegistry, observationEngine, verificationEngine)

    companion object {
        private const val MAX_STEPS = 10
        private const val DEFAULT_TIMEOUT_MS = 25000L
        private const val MAX_TASK_RECOVERY_ATTEMPTS = 3
    }

    suspend fun executePlan(
        plan: ActionPlan,
        conversationContext: ConversationContext,
        onStateChanged: ((AgentExecutionState) -> Unit)? = null
    ): ActionResult {
        VoiceLogger.agent("=== Starting Agent Execution Loop for Plan: \"${plan.goal}\" ===")
        onStateChanged?.invoke(AgentExecutionState.Planning(plan.goal))

        val steps = plan.steps.take(MAX_STEPS)
        if (steps.isEmpty()) {
            VoiceLogger.agent("Empty plan steps; returning immediate completion.")
            val res = ActionResult.success("noop", "Nothing to execute.")
            onStateChanged?.invoke(AgentExecutionState.Completed(res))
            return res
        }

        var lastResult = ActionResult.success("start", "Initiated")
        var recoveryAttemptsUsed = 0

        val completedWithinTimeout = withTimeoutOrNull(plan.timeoutMs.coerceAtMost(DEFAULT_TIMEOUT_MS)) {
            var stepIndex = 0
            while (stepIndex < steps.size) {
                val step = steps[stepIndex]

                onStateChanged?.invoke(
                    AgentExecutionState.ExecutingStep(step.stepIndex, steps.size, step.toolName)
                )

                if (step.requiresObservation) {
                    onStateChanged?.invoke(AgentExecutionState.Observing(step.toolName))
                }

                var stepResult = taskExecutor.executeStep(step)
                lastResult = stepResult

                onStateChanged?.invoke(AgentExecutionState.Verifying(step.toolName))

                // If step failed or could not be verified, attempt task-level recovery if budget permits
                if (!stepResult.success || !stepResult.isVerified) {
                    if (recoveryAttemptsUsed < MAX_TASK_RECOVERY_ATTEMPTS) {
                        recoveryAttemptsUsed++
                        VoiceLogger.agent("Step ${step.stepIndex} failed. Triggering recovery attempt $recoveryAttemptsUsed of $MAX_TASK_RECOVERY_ATTEMPTS...")
                        delay(350)
                        val obs = observationEngine.observe()
                        VoiceLogger.observe("Recovery observation: app=${obs.currentAppName}, screenType=${obs.screenAnalysis.type}")
                        stepResult = taskExecutor.executeStep(step)
                        lastResult = stepResult
                    }
                }

                // If still failed after recovery
                if (!stepResult.success || !stepResult.isVerified) {
                    val errorMsg = stepResult.errorReason ?: "Step ${step.stepIndex} verification failed."
                    VoiceLogger.agent("Agent execution aborted at step ${step.stepIndex}: $errorMsg")
                    onStateChanged?.invoke(AgentExecutionState.Failed(errorMsg))
                    return@withTimeoutOrNull stepResult
                }

                // Compact state update after each successful step
                val postObs = observationEngine.observe()
                onStateChanged?.invoke(
                    AgentExecutionState.StepCompleted(
                        step = step.stepIndex,
                        action = step.toolName,
                        status = "success",
                        currentApplication = postObs.currentAppName ?: postObs.currentPackage,
                        observedState = mapOf(
                            "screenType" to postObs.screenAnalysis.type.name,
                            "primaryText" to postObs.screenAnalysis.primaryText
                        )
                    )
                )

                // Record successful action into context
                conversationContext.previousActions.add("${step.toolName}: ${step.description}")
                stepIndex++
            }
            lastResult
        }

        return if (completedWithinTimeout != null) {
            VoiceLogger.agent("Agent Execution completed successfully.")
            onStateChanged?.invoke(AgentExecutionState.Completed(completedWithinTimeout))
            completedWithinTimeout
        } else {
            val timeoutReason = "Task exceeded timeout limit of ${plan.timeoutMs}ms."
            VoiceLogger.error("AGENT", timeoutReason)
            onStateChanged?.invoke(AgentExecutionState.Failed(timeoutReason))
            ActionResult.failure("timeout", timeoutReason)
        }
    }
}
