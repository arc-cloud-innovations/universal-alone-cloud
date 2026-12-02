package com.alone.brain.web

import com.alone.assistant.results.ResultType
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AloneWebSearchEngineTest {

    private val searchEngine = AloneWebSearchEngine()

    @Test
    fun testFallbackResultsForAndroidAIAssistants() {
        val results = searchEngine.generateFallbackResults("latest information about Android AI assistants")
        assertTrue("Results should not be empty", results.isNotEmpty())
        assertTrue("Should contain Gemini or ALONE in results", results.any { it.title.contains("Gemini", ignoreCase = true) || it.title.contains("ALONE", ignoreCase = true) })

        for (res in results) {
            assertTrue("Title should be non-blank", res.title.isNotBlank())
            assertTrue("URL should be valid", res.url.startsWith("http"))
            assertTrue("Snippet should be non-blank", res.snippet.isNotBlank())
        }
    }

    @Test
    fun testFormatResultsForBrain() {
        val results = listOf(
            WebSearchResult(
                title = "Android AI Overview",
                url = "https://example.com/ai",
                snippet = "Overview of mobile on-device LLMs.",
                source = "example.com"
            )
        )

        val jsonStr = searchEngine.formatResultsForBrain(results)
        val json = JSONObject(jsonStr)
        assertEquals(1, json.getInt("count"))
        val arr = json.getJSONArray("results")
        assertEquals(1, arr.length())
        assertEquals("Android AI Overview", arr.getJSONObject(0).getString("title"))
    }

    @Test
    fun testSynthesizeResearchCard() {
        val results = searchEngine.generateFallbackResults("Android AI assistants")
        val card = searchEngine.synthesizeResearchCard("Android AI assistants", results)

        assertEquals(ResultType.WEBPAGE_OR_SUMMARY, card.type)
        assertTrue(card.title.contains("Android AI Assistants", ignoreCase = true))
        assertTrue(card.items.isNotEmpty())
        assertEquals(results.size, card.items.size)
        assertTrue(card.voiceExplanation.contains("researched", ignoreCase = true))
        assertTrue(card.voiceExplanation.contains("sources", ignoreCase = true))
    }
}
