package com.alone.brain.tools

import android.content.Context
import com.alone.assistant.results.AssistantResult

/**
 * Risk classification for ALONE Assistant tools.
 * - LOW: Read-only, informational (web search, screen read, search files, read file)
 * - MEDIUM: Non-destructive state changes (open app, create folder, toggle wifi)
 * - HIGH: Destructive, sensitive, or irreversible actions (delete file, overwrite file)
 */
enum class RiskLevel {
    LOW,
    MEDIUM,
    HIGH
}

/**
 * Result of an individual tool execution.
 * @param success Whether the execution succeeded.
 * @param output String data payload returned to Mistral AI in the agent loop.
 * @param assistantResult Optional structured UI card for the assistant overlay.
 * @param voiceSummary Optional spoken sentence summarizing the tool result.
 * @param error Optional error message if execution failed.
 */
data class ToolExecutionResult(
    val success: Boolean,
    val output: String,
    val assistantResult: AssistantResult? = null,
    val voiceSummary: String? = null,
    val error: String? = null
) {
    companion object {
        fun success(output: String, assistantResult: AssistantResult? = null, voiceSummary: String? = null): ToolExecutionResult {
            return ToolExecutionResult(
                success = true,
                output = output,
                assistantResult = assistantResult,
                voiceSummary = voiceSummary
            )
        }

        fun failure(error: String, output: String = "Error: $error"): ToolExecutionResult {
            return ToolExecutionResult(
                success = false,
                output = output,
                error = error,
                voiceSummary = "I encountered an issue executing that tool: $error"
            )
        }
    }
}

/**
 * Unified interface representing an ALONE assistant capability.
 */
interface AloneTool {
    val name: String
    val description: String
    val parameters: Map<String, String> // parameter name -> type ("string", "integer", "boolean")
    val requiredParameters: List<String>
    val riskLevel: RiskLevel

    val requiresConfirmation: Boolean
        get() = riskLevel == RiskLevel.HIGH

    suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult
}
