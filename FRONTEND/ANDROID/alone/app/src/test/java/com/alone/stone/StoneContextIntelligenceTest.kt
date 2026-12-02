package com.alone.stone

import com.alone.stone.core.StoneCore
import com.alone.stone.intent.ConversationIntent
import com.alone.stone.response.DetailLevel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Master Verification Test Suite for Stone 1.0 Context-Aware Intelligence Engine.
 * Verifies all 12 core test specifications in Section 32 and multi-turn conversations in Section 33.
 */
class StoneContextIntelligenceTest {

    private lateinit var stone: StoneCore

    @Before
    fun setUp() {
        stone = StoneCore()
    }

    @Test
    fun test1_newQuestion() = runBlocking {
        val res = stone.processMessage("Who is the Google CEO?")
        assertEquals(ConversationIntent.NEW_QUESTION, res.intent)
        assertTrue(res.text.contains("Sundar Pichai", ignoreCase = true))
    }

    @Test
    fun test2_expandPreviousAnswer() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("Tell me more.")

        assertEquals(ConversationIntent.EXPAND_PREVIOUS_ANSWER, res.intent)
        assertTrue(res.text.contains("additional", ignoreCase = true) || res.text.contains("Education", ignoreCase = true))
    }

    @Test
    fun test3_followUpPronounHe() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("Where was he born?")

        assertEquals(ConversationIntent.FOLLOW_UP_QUESTION, res.intent)
        assertEquals("Sundar Pichai", res.activeEntity)
        assertTrue(res.text.contains("Madurai") || res.text.contains("Chennai") || res.text.contains("India"))
    }

    @Test
    fun test4_followUpPronounHis() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("What about his education?")

        assertEquals(ConversationIntent.FOLLOW_UP_QUESTION, res.intent)
        assertEquals("Sundar Pichai", res.activeEntity)
        assertTrue(res.text.contains("IIT Kharagpur") || res.text.contains("Stanford") || res.text.contains("Wharton"))
    }

    @Test
    fun test5_newQuestionDifferentCEO() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("Who is the Microsoft CEO?")

        assertEquals(ConversationIntent.NEW_QUESTION, res.intent)
        assertTrue(res.text.contains("Satya Nadella", ignoreCase = true))
    }

    @Test
    fun test6_requestShorter() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("Make it short.")

        assertEquals(ConversationIntent.REQUEST_SHORTER, res.intent)
        assertEquals(DetailLevel.LEVEL_0, res.detailLevel)
        assertTrue(res.text.isNotBlank())
    }

    @Test
    fun test7_requestSimplification() = runBlocking {
        stone.processMessage("Explain recursion.")
        val res = stone.processMessage("Explain it simply.")

        assertEquals(ConversationIntent.REQUEST_SIMPLIFICATION, res.intent)
        assertTrue(res.text.contains("simple terms", ignoreCase = true) || res.text.contains("step-by-step", ignoreCase = true))
    }

    @Test
    fun test8_completeInformation() = runBlocking {
        stone.processMessage("Explain Google.")
        val res = stone.processMessage("Give me complete information.")

        assertEquals(ConversationIntent.EXPAND_PREVIOUS_ANSWER, res.intent)
        assertEquals(DetailLevel.LEVEL_4, res.detailLevel)
    }

    @Test
    fun test9_followUpSearchRequired() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("What is his current salary?")

        assertEquals(ConversationIntent.FOLLOW_UP_QUESTION, res.intent)
        assertTrue(res.isSearch)
    }

    @Test
    fun test10_deepResearchCareer() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("Deep research his career.")

        assertEquals(ConversationIntent.RESEARCH_REQUEST, res.intent)
        assertTrue(res.isResearch)
        assertEquals("Sundar Pichai", res.activeEntity)
    }

    @Test
    fun test11_relatedTopicChange() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("What about Apple?")

        assertEquals(ConversationIntent.RELATED_TOPIC_CHANGE, res.intent)
        assertTrue(res.activeTopic?.contains("Apple", ignoreCase = true) == true)
    }

    @Test
    fun test12_expandAppleCEO() = runBlocking {
        stone.processMessage("Tell me about Apple CEO.")
        val res = stone.processMessage("Tell me more.")

        assertEquals(ConversationIntent.EXPAND_PREVIOUS_ANSWER, res.intent)
        assertTrue(res.text.contains("Tim Cook") || res.text.contains("Apple"))
    }

    @Test
    fun test13_comparisonBetweenCEOs() = runBlocking {
        stone.processMessage("Tell me about Apple CEO.")
        val res = stone.processMessage("Compare him with the Google CEO.")

        assertEquals(ConversationIntent.REQUEST_COMPARISON, res.intent)
        assertTrue(res.text.contains("Comparison", ignoreCase = true))
    }

    @Test
    fun test14_controlStoneYouTubeTask() = runBlocking {
        stone.processMessage("Who is the Google CEO?")
        val res = stone.processMessage("Now open YouTube and search for him.")

        assertEquals(ConversationIntent.CONTROL_REQUEST, res.intent)
        assertTrue(res.isControl)
        assertTrue(res.text.contains("YouTube", ignoreCase = true))
    }
}
