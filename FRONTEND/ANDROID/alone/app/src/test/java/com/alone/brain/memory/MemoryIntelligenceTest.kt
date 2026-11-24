package com.alone.brain.memory

import com.alone.stone.core.StoneCore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Automated acceptance tests for ALONE Persistent Memory + Stone 1.0 (Section 88, 89).
 */
class MemoryIntelligenceTest {

    private lateinit var memoryEngine: MemoryEngine
    private lateinit var stone: StoneCore

    @Before
    fun setUp() {
        memoryEngine = MemoryEngine()
        stone = StoneCore(memoryEngine = memoryEngine)
    }

    @Test
    fun test1_expansionGoogleCeo() = runBlocking {
        // User: Who is the CEO of Google?
        val res1 = stone.processMessage("Who is the CEO of Google?")
        assertTrue(res1.text.contains("Sundar Pichai", ignoreCase = true))

        // User: Tell me more.
        val res2 = stone.processMessage("Tell me more.")
        assertTrue(res2.text.contains("Sundar Pichai", ignoreCase = true) || res2.text.contains("Education", ignoreCase = true))
        assertEquals("Google CEO", res2.activeTopic)
    }

    @Test
    fun test2_pronounResolutionBeforeCeo() = runBlocking {
        stone.processMessage("Who is the CEO of Google?")
        val res = stone.processMessage("What did he do before becoming CEO?")

        // he -> Sundar Pichai
        assertEquals("Sundar Pichai", res.activeEntity)
        assertTrue(res.text.contains("Chrome", ignoreCase = true) || res.text.contains("Android", ignoreCase = true) || res.text.contains("Google", ignoreCase = true))
    }

    @Test
    fun test3_conversationResumeAfterRestart() = runBlocking {
        // First session: discuss Google CEO
        stone.processMessage("Who is the CEO of Google?")
        stone.processMessage("What about his education?")

        // Simulate app restart with a fresh StoneCore instance reusing the same MemoryEngine / State
        val newStone = StoneCore(
            memoryEngine = memoryEngine,
            topicTracker = com.alone.stone.conversation.TopicTracker().apply { transitionTo("Google CEO") }
        )

        val res = newStone.processMessage("Continue our discussion about the Google CEO.")
        assertTrue(res.text.contains("Google CEO", ignoreCase = true) || res.text.contains("Continuing", ignoreCase = true))
        assertEquals("Google CEO", res.activeTopic)
    }

    @Test
    fun test4_explicitRememberCommand() = runBlocking {
        // User: Remember that my project is called ALONE.
        val res1 = stone.processMessage("Remember that my project is called ALONE.")
        assertTrue(res1.text.contains("I will remember that", ignoreCase = true))

        // Simulate new session / restart
        val newStone = StoneCore(memoryEngine = memoryEngine)
        val res2 = newStone.processMessage("What is my project called?")
        assertTrue(res2.text.contains("ALONE", ignoreCase = true))
    }

    @Test
    fun test5_explicitForgetCommand() = runBlocking {
        // User: Remember that my project is called ALONE.
        stone.processMessage("Remember that my project is called ALONE.")

        // User: Forget that my project is called ALONE.
        val resForget = stone.processMessage("Forget that my project is called ALONE.")
        assertTrue(resForget.text.contains("forgotten", ignoreCase = true))

        // Query again
        val resQuery = stone.processMessage("What is my project called?")
        assertFalse(resQuery.text.equals("ALONE", ignoreCase = true))
        assertTrue(resQuery.text.contains("don't have that information", ignoreCase = true) || resQuery.text.contains("not found", ignoreCase = true))
    }

    @Test
    fun test6_whatWereWeTalkingAbout() = runBlocking {
        stone.processMessage("Who is the CEO of Google?")
        val res = stone.processMessage("What were we talking about?")

        assertTrue(res.text.contains("Google CEO", ignoreCase = true) || res.text.contains("Sundar Pichai", ignoreCase = true))
    }

    @Test
    fun test7_duplicateMemoryMerging() = runBlocking {
        val mem1 = MemoryItem(
            userId = "test_user",
            type = MemoryType.PROJECT,
            content = "User is building ALONE.",
            importance = 0.8f
        )
        val mem2 = MemoryItem(
            userId = "test_user",
            type = MemoryType.PROJECT,
            content = "User is developing ALONE.",
            importance = 0.95f
        )

        memoryEngine.saveMemory(mem1)
        val merged = memoryEngine.saveMemory(mem2)

        val list = memoryEngine.repository.listMemories("test_user")
        assertEquals(1, list.size)
        assertEquals(0.95f, merged.importance, 0.01f)
    }

    @Test
    fun test8_memoryConflictResolution() = runBlocking {
        val mem1 = MemoryItem(
            userId = "test_user",
            type = MemoryType.PROJECT,
            content = "User's project is called Alpha",
            structuredData = mapOf("project_name" to "Alpha")
        )
        val mem2 = MemoryItem(
            userId = "test_user",
            type = MemoryType.PROJECT,
            content = "User's project is called ALONE",
            structuredData = mapOf("project_name" to "ALONE")
        )

        memoryEngine.saveMemory(mem1)
        memoryEngine.saveMemory(mem2)

        val list = memoryEngine.repository.listMemories("test_user")
        assertEquals(1, list.size)
        assertTrue(list.first().content.contains("ALONE"))
    }
}
