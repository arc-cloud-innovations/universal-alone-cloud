package com.alone.brain.response

import android.util.Log

/**
 * Diagnostic trace entry for assistant dialogue and execution pipeline.
 */
data class ExecutionTrace(
    val userIntent: String,
    val brainDecision: String,
    val taskPlan: String,
    val selectedTool: String,
    val currentApp: String,
    val currentScreen: String,
    val discoveredElement: String,
    val action: String,
    val result: String,
    val verification: String,
    val generatedResponse: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Developer debug logger for ALONE conversation and response pipeline.
 * Keeps all technical and internal information completely hidden from normal voice and UI outputs
 * while recording full end-to-end telemetry in system logs.
 */
object ConversationDebugLogger {

    private const val TAG = "ALONE_CONVERSATION"
    private val traceBuffer = mutableListOf<ExecutionTrace>()

    fun logTrace(trace: ExecutionTrace) {
        traceBuffer.add(trace)
        if (traceBuffer.size > 50) {
            traceBuffer.removeAt(0)
        }

        val logOutput = buildString {
            appendLine("========== ALONE CONVERSATION PIPELINE TRACE ==========")
            appendLine("User Intent:        ${trace.userIntent}")
            appendLine("Brain Decision:     ${trace.brainDecision}")
            appendLine("Task Plan:          ${trace.taskPlan}")
            appendLine("Selected Tool:      ${trace.selectedTool}")
            appendLine("Current App:        ${trace.currentApp}")
            appendLine("Current Screen:     ${trace.currentScreen}")
            appendLine("Discovered Element: ${trace.discoveredElement}")
            appendLine("Action:             ${trace.action}")
            appendLine("Result:             ${trace.result}")
            appendLine("Verification:       ${trace.verification}")
            appendLine("Generated Response: ${trace.generatedResponse}")
            appendLine("========================================================")
        }
        Log.i(TAG, logOutput)
    }

    fun getRecentTraces(): List<ExecutionTrace> = traceBuffer.toList()
}
