package com.alone.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextEngineTest {

    @Test
    fun testAssembleBasicContext() {
        val engine = ContextEngine()
        val messages = listOf(
            ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Explain Docker"),
            ChatMessage(conversationId = "c1", role = MessageRole.ASSISTANT, content = "Docker is a containerization platform.")
        )

        val assembled = engine.assembleContext(
            systemPrompt = "You are ALONE.",
            messages = messages
        )

        assertEquals(3, assembled.size) // system + user + assistant
        assertEquals("system", assembled[0]["role"])
        assertTrue(assembled[0]["content"]?.contains("You are ALONE.") == true)
        assertEquals("user", assembled[1]["role"])
        assertEquals("Explain Docker", assembled[1]["content"])
        assertEquals("assistant", assembled[2]["role"])
    }

    @Test
    fun testContextIncludesSummaryAndMemories() {
        val engine = ContextEngine()
        val memories = listOf("User prefers concise answers", "User speaks English and Telugu")

        val assembled = engine.assembleContext(
            systemPrompt = "You are ALONE.",
            messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hello")),
            summary = "User asked about quantum computing earlier.",
            memories = memories,
            deviceContext = mapOf("battery" to "85%")
        )

        val systemMsg = assembled[0]["content"] ?: ""
        assertTrue(systemMsg.contains("Earlier Conversation Summary: User asked about quantum computing earlier."))
        assertTrue(systemMsg.contains("User prefers concise answers"))
        assertTrue(systemMsg.contains("Device Status:"))
    }

    @Test
    fun testWorkingMemoryUpdateAndClear() {
        val memory = WorkingMemory()
        memory.updateTurn(
            user = "Open YouTube",
            assistant = "Opened YouTube",
            action = "device.open_application"
        )

        assertEquals("Open YouTube", memory.lastUserQuery)
        assertEquals("Opened YouTube", memory.lastAssistantResponse)
        assertEquals("device.open_application", memory.lastAction)

        memory.clear()
        org.junit.Assert.assertNull(memory.lastUserQuery)
        org.junit.Assert.assertNull(memory.lastAction)
    }
}
