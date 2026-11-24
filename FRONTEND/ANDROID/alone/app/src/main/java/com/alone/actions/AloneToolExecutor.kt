package com.alone.actions

import android.content.Context
import android.util.Log
import com.alone.assistant.results.AssistantResult
import com.alone.brain.MistralClient
import com.alone.brain.StructuredIntent
import com.alone.verification.ActionVerifier

data class ToolResult(
    val success: Boolean,
    val message: String,
    val data: Any? = null,
    val error: String? = null,
    val requiresConfirmation: Boolean = false,
    val assistantResult: AssistantResult? = null
)

interface ToolExecutorInterface {
    suspend fun executeTool(intentName: String, target: String, parameters: Map<String, Any> = emptyMap()): ToolResult
    suspend fun verifyTool(intentName: String, target: String, result: Any?): Boolean
}

/**
 * Validated Android Tool Execution & Verification Layer for ALONE.
 * Bridges Brain plans with real device actions, accessibility automation, and system tools.
 */
class AloneToolExecutor(
    private val context: Context,
    private val actionRegistry: ActionRegistry = ActionRegistry(),
    private val mistralClient: MistralClient = MistralClient()
) : ToolExecutorInterface {

    companion object {
        private const val TAG = "AloneToolExecutor"
        private val SENSITIVE_INTENTS = setOf("DELETE_DATA", "PURCHASE", "MAKE_CALL", "SEND_SMS")
    }

    private val actionExecutor = ActionExecutor(context, actionRegistry, mistralClient)
    private val actionVerifier = ActionVerifier(context)

    override suspend fun executeTool(
        intentName: String,
        target: String,
        parameters: Map<String, Any>
    ): ToolResult {
        Log.i(TAG, "Preparing to execute tool: $intentName on target: \"$target\"")

        // 1. Safety check for sensitive operations
        if (intentName in SENSITIVE_INTENTS) {
            Log.w(TAG, "Sensitive tool $intentName requested. Flagging for confirmation.")
            return ToolResult(
                success = false,
                message = "This action requires your confirmation. Do you want me to proceed?",
                requiresConfirmation = true
            )
        }

        // 2. Execution via ActionExecutor
        return try {
            val effectiveIntent = if (intentName == "call.contact") "CALL_CONTACT" else intentName
            val structuredIntent = StructuredIntent(intent = effectiveIntent, target = target, parameters = parameters)
            val result = actionExecutor.execute(structuredIntent)
            val lastAssistantResult = actionExecutor.lastAssistantResult

            val message = lastAssistantResult?.voiceExplanation
                ?: result.message.ifBlank { "Action executed successfully." }

            ToolResult(
                success = result.success,
                message = message,
                data = result,
                assistantResult = lastAssistantResult
            )
        } catch (e: Exception) {
            Log.e(TAG, "Tool execution failed: ${e.message}", e)
            ToolResult(
                success = false,
                message = "I couldn't complete that action due to an error.",
                error = e.message
            )
        }
    }

    override suspend fun verifyTool(
        intentName: String,
        target: String,
        result: Any?
    ): Boolean {
        Log.i(TAG, "Verifying tool execution for: $intentName")
        return try {
            if (result is ActionResult) {
                actionVerifier.verify(intentName, target, result)
            } else {
                true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Action verification encountered an issue: ${e.message}")
            false
        }
    }
}

/**
 * Fake implementation of ToolExecutor for unit testing.
 */
class FakeToolExecutor(
    var cannedResult: ToolResult = ToolResult(success = true, message = "Tool executed successfully"),
    var cannedVerification: Boolean = true
) : ToolExecutorInterface {
    var lastExecutedTool: String? = null

    override suspend fun executeTool(intentName: String, target: String, parameters: Map<String, Any>): ToolResult {
        lastExecutedTool = intentName
        return cannedResult
    }

    override suspend fun verifyTool(intentName: String, target: String, result: Any?): Boolean {
        return cannedVerification
    }
}
