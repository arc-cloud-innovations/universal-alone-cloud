package com.alone.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredResponseParserTest {

    @Test
    fun testParsePlainAnswer() {
        val input = "Quantum computing relies on qubits and superposition."
        val result = StructuredResponseParser.parse(input)
        assertTrue(result is ParsedModelResponse.Answer)
        assertEquals(input, (result as ParsedModelResponse.Answer).text)
    }

    @Test
    fun testParseDirectJsonToolCall() {
        val json = """
            {
              "type": "tool_call",
              "tool": "device.open_application",
              "arguments": {
                "application": "YouTube"
              }
            }
        """.trimIndent()
        val result = StructuredResponseParser.parse(json)
        assertTrue(result is ParsedModelResponse.ToolCall)
        val toolCall = result as ParsedModelResponse.ToolCall
        assertEquals("device.open_application", toolCall.tool)
        assertEquals("YouTube", toolCall.arguments["application"])
    }

    @Test
    fun testParseMarkdownEmbeddedToolCall() {
        val text = """
            Sure, I will open that application for you:
            ```json
            {
              "type": "tool_call",
              "tool": "device.open_application",
              "arguments": {
                "application": "WhatsApp"
              }
            }
            ```
        """.trimIndent()
        val result = StructuredResponseParser.parse(text)
        assertTrue(result is ParsedModelResponse.ToolCall)
        val toolCall = result as ParsedModelResponse.ToolCall
        assertEquals("device.open_application", toolCall.tool)
        assertEquals("WhatsApp", toolCall.arguments["application"])
    }

    @Test
    fun testParseClarification() {
        val json = """
            {
              "type": "clarification",
              "question": "Which application would you like me to open?"
            }
        """.trimIndent()
        val result = StructuredResponseParser.parse(json)
        assertTrue(result is ParsedModelResponse.Clarification)
        assertEquals("Which application would you like me to open?", (result as ParsedModelResponse.Clarification).question)
    }

    @Test
    fun testParseAgentTask() {
        val json = """
            {
              "type": "agent_task",
              "goal": "Search YouTube for Telugu movies"
            }
        """.trimIndent()
        val result = StructuredResponseParser.parse(json)
        assertTrue(result is ParsedModelResponse.AgentTask)
        assertEquals("Search YouTube for Telugu movies", (result as ParsedModelResponse.AgentTask).goal)
    }

    @Test
    fun testParseMalformedJsonFallsBackToAnswer() {
        val broken = "{ type: tool_call, missing_quotes }"
        val result = StructuredResponseParser.parse(broken)
        assertTrue(result is ParsedModelResponse.Answer)
        assertEquals(broken, (result as ParsedModelResponse.Answer).text)
    }
}
