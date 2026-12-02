package com.alone.agent

import com.alone.naturallanguage.models.ActionResult
import com.alone.naturallanguage.models.PlanStep
import com.alone.tools.ToolRegistry
import com.alone.voice.VoiceLogger
import kotlinx.coroutines.delay

/**
 * Executes individual planned task steps through the controlled ToolRegistry.
 * Implements the Observe -> Act -> Observe -> Verify execution lifecycle
 * with limited recovery (up to 2 retries per action).
 */
class TaskExecutor(
    private val toolRegistry: ToolRegistry,
    private val observationEngine: ObservationEngine,
    private val verificationEngine: VerificationEngine
) {

    suspend fun executeStep(step: PlanStep): ActionResult {
        VoiceLogger.agent("TaskExecutor: Executing Step ${step.stepIndex} -> \"${step.toolName}\" (${step.description})")

        var attempts = 0
        val maxRetries = 2
        var lastResult: ActionResult = ActionResult.failure(step.toolName, "Uninitialized")

        while (attempts <= maxRetries) {
            attempts++
            step.status = "executing"

            // 1. Observe pre-state
            val preObs = observationEngine.observe()
            step.observation = "app=${preObs.currentAppName}, pkg=${preObs.currentPackage}, screen=${preObs.screenAnalysis.type}"
            if (step.requiresObservation) {
                VoiceLogger.observe("Pre-step observation: screenType=${preObs.screenAnalysis.type}")
            }

            // 2. Dispatch through ToolRegistry
            val result = toolRegistry.executeTool(step.toolName, step.parameters)
            if (!result.success) {
                step.error = result.errorReason
                VoiceLogger.agent("Step ${step.stepIndex} attempt $attempts failed: ${result.errorReason}")
                if (attempts <= maxRetries) {
                    delay(250)
                    continue
                }
                step.status = "failed"
                return result
            }

            // 3. Observe post-state
            val postObs = observationEngine.observe()
            step.observation = "app=${postObs.currentAppName}, pkg=${postObs.currentPackage}, screen=${postObs.screenAnalysis.type}"

            // 4. Verify real outcome
            val verified = verificationEngine.verify(
                action = step.toolName,
                parameters = step.parameters,
                result = result,
                strategy = step.verificationStrategy
            )

            if (!verified && attempts <= maxRetries) {
                VoiceLogger.verify("Step ${step.stepIndex} verification unconfirmed on attempt $attempts, retrying...")
                delay(250)
                continue
            }

            step.status = if (verified) "success" else "unverified"
            step.result = result.message
            lastResult = result.copy(isVerified = verified)
            return lastResult
        }

        step.status = "failed"
        return lastResult
    }
}
