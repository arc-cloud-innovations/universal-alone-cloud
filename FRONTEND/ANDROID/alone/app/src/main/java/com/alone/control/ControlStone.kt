package com.alone.control

import android.content.Context
import android.util.Log
import com.alone.control.agents.AgentRegistry
import com.alone.control.agents.AgentSelector
import com.alone.control.agents.ControlAgent
import com.alone.control.agents.youtube.YouTubeAgent
import com.alone.control.execution.ExecutionContext
import com.alone.control.execution.ExecutionResult
import com.alone.control.execution.ExecutionState
import com.alone.control.recovery.FailureReason

/**
 * Control Stone 1.0 — Reusable Android Control Agent Core.
 * Orchestrates task planning, capability discovery, agent selection,
 * execution, UI observation, verification, and recovery.
 */
class ControlStone(
    private val context: Context,
    val agentRegistry: AgentRegistry = AgentRegistry()
) {
    companion object {
        private const val TAG = "ControlStone"
        const val VERSION = "1.0.0"

        @Volatile
        private var instance: ControlStone? = null

        fun getInstance(context: Context): ControlStone {
            return instance ?: synchronized(this) {
                instance ?: ControlStone(context.applicationContext).also {
                    it.initializeDefaultAgents()
                    instance = it
                }
            }
        }
    }

    private val agentSelector = AgentSelector(agentRegistry)

    init {
        initializeDefaultAgents()
    }

    private fun initializeDefaultAgents() {
        if (agentRegistry.findAgent("YouTubeAgent") == null) {
            val youtubeAgent = YouTubeAgent(context)
            agentRegistry.registerAgent(youtubeAgent)
            Log.i(TAG, "Initialized default Control Stone agents. Registered: YouTubeAgent 1.0")
        }
    }

    fun registerAgent(agent: ControlAgent) {
        agentRegistry.registerAgent(agent)
    }

    /**
     * Executes a normalized ControlTask through registered agents.
     * Flow:
     * Task Understanding -> Capability Discovery -> Agent Selection -> Task Planning -> Agent Execution -> Verification
     */
    suspend fun executeTask(task: ControlTask): ExecutionResult {
        Log.i(TAG, "[CONTROL] Task received: id=${task.taskId}, domain=${task.domain}, app=${task.application.name}, intent=${task.intent}")

        val executionContext = ExecutionContext(
            taskId = task.taskId,
            domain = task.domain
        )

        // 0. Sensitive App Safety Boundary
        val sensitiveDetector = com.alone.security.SensitiveAppDetector.getInstance(context)
        if (sensitiveDetector.isSensitive(task.application.packageName) || sensitiveDetector.isSensitive(task.application.name)) {
            Log.w(TAG, "[CONTROL] Task rejected: Application ${task.application.name} is classified as sensitive/financial.")
            executionContext.updateState(ExecutionState.FAILED)
            return ExecutionResult(
                success = false,
                action = "SENSITIVE_APP_RESTRICTION",
                target = task.application.name,
                observed = false,
                verified = false,
                error = "ALONE has restricted automation for sensitive application '${task.application.name}' for security.",
                failureReason = FailureReason.SECURITY_RESTRICTED
            )
        }

        // 1. Select Agent
        val agent = agentSelector.selectAgent(task)
        if (agent == null) {
            Log.e(TAG, "[CONTROL] No registered agent can handle task for app '${task.application.name}' (domain: ${task.domain})")
            executionContext.updateState(ExecutionState.FAILED)
            return ExecutionResult(
                success = false,
                action = "AGENT_SELECTION",
                target = task.application.name,
                observed = false,
                verified = false,
                error = "No agent available to control ${task.application.name}",
                failureReason = FailureReason.UNSUPPORTED_OPERATION
            )
        }

        Log.i(TAG, "[CONTROL] Agent selected: ${agent.name} v${agent.version}")

        // 2. Plan Actions
        val plan = try {
            agent.plan(task)
        } catch (e: Exception) {
            Log.e(TAG, "[CONTROL] Planning failed for agent ${agent.name}", e)
            executionContext.updateState(ExecutionState.FAILED)
            return ExecutionResult(
                success = false,
                action = "TASK_PLANNING",
                target = agent.name,
                observed = false,
                verified = false,
                error = "Failed to generate action plan: ${e.message}",
                failureReason = FailureReason.UNKNOWN_ERROR
            )
        }

        Log.i(TAG, "[CONTROL] Action plan generated: ${plan.actions.size} actions")

        // 2.5 Capability Requirement & Accessibility State Check
        val requiresA11y = plan.requiresAccessibility()
        val a11yManager = com.alone.accessibility.AccessibilityStateManager.getInstance(context)
        val isA11yEnabled = a11yManager.isAccessibilityServiceEnabled()

        if (requiresA11y && !isA11yEnabled) {
            Log.i(TAG, "[CONTROL] Task ${task.taskId} requires AccessibilityService, but service is currently disabled. Pausing and staging task.")
            executionContext.updateState(ExecutionState.WAITING_FOR_PERMISSION)

            val pendingTask = com.alone.control.task.PendingTask.fromControlTask(
                task = task,
                currentStep = 0,
                status = com.alone.control.task.TaskStatus.WAITING_FOR_ACCESSIBILITY
            )
            com.alone.control.task.TaskResumeManager.getInstance(context).savePendingTask(pendingTask)

            // Stage voice confirmation prompt
            a11yManager.requestUserEnableService { speechPrompt ->
                com.alone.voice.VoiceManager.getInstance(context).speak(speechPrompt)
            }

            return ExecutionResult(
                success = false,
                action = "A11Y_REQUIREMENT_DETECTED",
                target = "accessibility_service",
                observed = false,
                verified = false,
                error = com.alone.accessibility.AccessibilityStateManager.PROMPT_REQUEST_ACCESSIBILITY,
                failureReason = FailureReason.ACCESSIBILITY_REQUIRED
            )
        }

        // 3. Execute with Agent
        return try {
            val result = agent.execute(plan, executionContext)
            if (result.success) {
                Log.i(TAG, "[CONTROL] Task ${task.taskId} completed successfully: verified=${result.verified}")
            } else if (result.failureReason == FailureReason.ACCESSIBILITY_REQUIRED) {
                Log.i(TAG, "[CONTROL] Agent execution requires accessibility. Staging pending task.")
                val pendingTask = com.alone.control.task.PendingTask.fromControlTask(
                    task = task,
                    currentStep = 0,
                    status = com.alone.control.task.TaskStatus.WAITING_FOR_ACCESSIBILITY
                )
                com.alone.control.task.TaskResumeManager.getInstance(context).savePendingTask(pendingTask)
                a11yManager.requestUserEnableService { speechPrompt ->
                    com.alone.voice.VoiceManager.getInstance(context).speak(speechPrompt)
                }
            } else {
                Log.w(TAG, "[CONTROL] Task ${task.taskId} failed: ${result.error} (reason: ${result.failureReason})")
            }
            result
        } catch (e: Exception) {
            Log.e(TAG, "[CONTROL] Execution exception for task ${task.taskId}", e)
            executionContext.updateState(ExecutionState.FAILED)
            ExecutionResult(
                success = false,
                action = "EXECUTE",
                target = agent.name,
                observed = false,
                verified = false,
                error = e.message ?: "Unknown execution error",
                failureReason = FailureReason.UNKNOWN_ERROR
            )
        }
    }
}
