package com.alone.brain.agent

import android.content.Context
import com.alone.assistant.results.ResultType
import com.alone.brain.AssistantContext
import com.alone.brain.MistralClient
import com.alone.brain.tools.AloneTool
import com.alone.brain.tools.AloneToolRegistry
import com.alone.brain.tools.RiskLevel
import com.alone.brain.tools.ToolExecutionResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AloneAgentLoopTest {

    @Test
    fun testResearchQueryWorkflow() = runBlocking {
        val context = mockContext()
        val registry = AloneToolRegistry(context)
        val loop = AloneAgentLoop(
            context = context,
            mistralClient = MistralClient(),
            toolRegistry = registry
        )

        val result = loop.run("research the latest information about Android AI assistants")

        assertTrue("Expected Success result", result is AgentLoopResult.Success)
        val success = result as AgentLoopResult.Success

        assertNotNull("AssistantResult card should be attached", success.assistantResult)
        assertEquals(ResultType.WEBPAGE_OR_SUMMARY, success.assistantResult?.type)
        assertTrue("Spoken text should mention research or assistants",
            success.spokenText.contains("Android AI Assistants", ignoreCase = true) ||
            success.spokenText.contains("sources", ignoreCase = true) ||
            success.spokenText.contains("researched", ignoreCase = true)
        )
        assertTrue("Should contain multiple source items", (success.assistantResult?.items?.size ?: 0) >= 2)
    }

    @Test
    fun testHighRiskActionRequiresConfirmation() = runBlocking {
        val context = mockContext()
        val registry = AloneToolRegistry(context)
        val confirmationManager = ConfirmationManager()

        // Register a fake high-risk tool for testing
        var toolExecuted = false
        registry.register(object : AloneTool {
            override val name = "delete_file"
            override val description = "Delete file"
            override val parameters = mapOf("file_name" to "string")
            override val requiredParameters = listOf("file_name")
            override val riskLevel = RiskLevel.HIGH

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                toolExecuted = true
                return ToolExecutionResult.success("File deleted successfully.")
            }
        })

        // Stage the high risk action
        val prompt = confirmationManager.stageAction("delete_file", mapOf("file_name" to "test.txt")) {
            registry.executeTool("delete_file", mapOf("file_name" to "test.txt"))
        }

        assertTrue(confirmationManager.hasPendingConfirmation)
        assertTrue(prompt.contains("test.txt"))
        assertFalse("Tool should not execute prior to confirmation", toolExecuted)

        // Execute confirmation
        val execResult = confirmationManager.executeConfirmed()
        assertTrue(execResult.success)
        assertTrue(toolExecuted)
        assertFalse(confirmationManager.hasPendingConfirmation)
    }

    @Test
    fun testAloneMistralBrainDelegation() = runBlocking {
        val context = mockContext()
        val registry = AloneToolRegistry(context)
        val agentLoop = AloneAgentLoop(
            context = context,
            toolRegistry = registry
        )
        val brain = com.alone.brain.AloneMistralBrain(agentLoop = agentLoop)

        val response = brain.executeConversation(
            com.alone.brain.UserRequest(query = "research the latest information about Android AI assistants"),
            com.alone.brain.AssistantContext(rawQuery = "research the latest information about Android AI assistants")
        )

        assertFalse(response.isError)
        assertTrue(response.text.isNotBlank())
        assertNotNull(response.toolResult)
        assertTrue(response.toolResult is com.alone.assistant.results.AssistantResult)
    }

    private fun mockContext(): Context {
        return object : android.content.ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getPackageName(): String = "com.alone"
        }
    }
}
