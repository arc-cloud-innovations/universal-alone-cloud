package com.alone.stone

import com.alone.stone.prompting.PromptContext
import com.alone.stone.prompting.PromptPreferences
import com.alone.stone.prompting.PromptRequest
import com.alone.stone.prompting.PromptResult
import org.junit.Assert.*
import org.junit.Test

class StonePromptingTest {

    @Test
    fun testPromptRequestAndContext() {
        val ctx = PromptContext(
            lastTopic = "Google AI Strategy",
            currentEntity = "Google",
            previousAnswer = "Google announced Gemini..."
        )
        val pref = PromptPreferences(
            language = "English",
            verbosity = "detailed",
            format = "table"
        )
        val req = PromptRequest(
            input = "Tell me more about it.",
            context = ctx,
            preferences = pref
        )

        assertEquals("Tell me more about it.", req.input)
        assertEquals("Google", req.context.currentEntity)
        assertEquals("table", req.preferences.format)
        assertEquals("detailed", req.preferences.verbosity)
    }

    @Test
    fun testPromptResultModel() {
        val res = PromptResult(
            promptId = "prompt_test123",
            rawInput = "Who is Google's CEO?",
            normalizedInput = "Who is Google's CEO?",
            intent = "QUESTION",
            intentConfidence = 0.95,
            topics = listOf("Google"),
            entities = listOf("Google"),
            knowledgeDepth = "NORMAL",
            freshness = "CURRENT",
            researchRequired = false
        )

        assertEquals("prompt_test123", res.promptId)
        assertEquals("QUESTION", res.intent)
        assertEquals(0.95, res.intentConfidence, 0.01)
        assertEquals("CURRENT", res.freshness)
        assertFalse(res.isAmbiguous)
    }
}
