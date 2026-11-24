package com.alone.naturallanguage

import com.alone.naturallanguage.models.MessageSource
import com.alone.naturallanguage.models.ResponseMode
import com.alone.naturallanguage.models.UserMessage
import com.alone.naturallanguage.provider.LocalRuleLanguageProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Comprehensive Unit Test Suite for ALONE Natural Interaction Engine
 * and Natural Response Intelligence.
 *
 * Validates all 14 mandatory interaction scenarios from the specification:
 * 1. Open YouTube
 * 2. Can you open YouTube for me?
 * 3. What's my battery?
 * 4. Open YouTube and search for Telugu songs.
 * 5. Actually search for old Telugu songs instead.
 * 6. Play the second result.
 * 7. No, the first one.
 * 8. Stop.
 * 9. What is artificial intelligence?
 * 10. Read what's on my screen.
 * 11. Click the search button.
 * 12. Do that again.
 * 13. Open that app.
 * 14. Send this to John.
 */
class NaturalInteractionEngineTest {

    private lateinit var languageProvider: LocalRuleLanguageProvider
    private lateinit var interactionEngine: NaturalInteractionEngine

    @Before
    fun setUp() {
        languageProvider = LocalRuleLanguageProvider()
        interactionEngine = NaturalInteractionEngine(
            context = null, // Runs with local headless simulated execution for fast JVM tests
            languageProvider = languageProvider
        )
    }

    private fun msg(text: String): UserMessage = UserMessage(
        text = text,
        source = MessageSource.VOICE
    )

    // Test 1: Open YouTube
    @Test
    fun testOpenYouTube() = runBlocking {
        val response = interactionEngine.handleMessage(msg("Open YouTube."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue(response.shouldSpeak)
        assertTrue("Expected natural confirmation for YouTube: \"${response.text}\"",
            response.text.contains("YouTube", ignoreCase = true) && response.text.contains("open", ignoreCase = true))
        assertFalse("Should not be generic 'Done.'", response.text.equals("Done.", ignoreCase = true))
    }

    // Test 2: Can you open YouTube for me? (Phrasing variation)
    @Test
    fun testOpenYouTubePhrasingVariation() = runBlocking {
        val response = interactionEngine.handleMessage(msg("Can you open YouTube for me?"))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Expected natural confirmation matching user phrasing: \"${response.text}\"",
            response.text.contains("YouTube", ignoreCase = true))
        assertFalse("Should not be generic 'Done.'", response.text.equals("Done.", ignoreCase = true))
    }

    // Test 3: What's my battery?
    @Test
    fun testGetBattery() = runBlocking {
        val response = interactionEngine.handleMessage(msg("What's my battery?"))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Response should contain real battery info: \"${response.text}\"",
            response.text.contains("battery", ignoreCase = true) || response.text.contains("%"))
        assertFalse("Should not hallucinate or be empty", response.text.isBlank())
    }

    // Test 4: Open YouTube and search for Telugu songs (Multi-step action)
    @Test
    fun testMultiStepSearch() = runBlocking {
        val response = interactionEngine.handleMessage(msg("Open YouTube and search for Telugu songs."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Response should explain multi-step completion naturally: \"${response.text}\"",
            response.text.contains("YouTube", ignoreCase = true) && response.text.contains("Telugu songs", ignoreCase = true))
        assertFalse("Should not be multi-line raw step logs", response.text.contains("Action 1 completed"))
    }

    // Test 5: Mid-task modification: Actually search for old Telugu songs instead
    @Test
    fun testMidTaskModification() = runBlocking {
        // Step A: Initial search
        interactionEngine.handleMessage(msg("Open YouTube and search for Telugu songs."))

        // Step B: Mid-task user correction
        val response = interactionEngine.handleMessage(msg("Actually search for old Telugu songs instead."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        val context = interactionEngine.conversationManager.contextManager.context
        assertEquals("old Telugu songs", context.lastSearch)
    }

    // Test 6: Play the second result
    @Test
    fun testPlaySecondResult() = runBlocking {
        val context = interactionEngine.conversationManager.contextManager.context
        context.recentSearchResults.addAll(listOf("Telugu Melodies 2024", "Classic Telugu Hits", "Folk Songs"))

        val response = interactionEngine.handleMessage(msg("Play the second result."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Should acknowledge playing the second result: \"${response.text}\"",
            response.text.contains("second", ignoreCase = true) || response.text.contains("Classic Telugu Hits", ignoreCase = true))
    }

    // Test 7: Selection update: No, the first one
    @Test
    fun testSelectionUpdateFirstOne() = runBlocking {
        val context = interactionEngine.conversationManager.contextManager.context
        context.recentSearchResults.addAll(listOf("Telugu Melodies 2024", "Classic Telugu Hits", "Folk Songs"))

        val response = interactionEngine.handleMessage(msg("No, the first one."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Should update selection to first item: \"${response.text}\"",
            response.text.contains("first", ignoreCase = true) || response.text.contains("Telugu Melodies", ignoreCase = true))
    }

    // Test 8: Stop / Cancel
    @Test
    fun testUserCancellation() = runBlocking {
        val response = interactionEngine.handleMessage(msg("Stop."))
        assertEquals(ResponseMode.CANCELLED, response.mode)
        assertEquals("Okay, I've stopped.", response.text)
    }

    // Test 9: Conversational question without device tools: What is artificial intelligence?
    @Test
    fun testConversationalQuestion() = runBlocking {
        val response = interactionEngine.handleMessage(msg("What is artificial intelligence?"))
        assertEquals(ResponseMode.ANSWER, response.mode)
        assertTrue("Should give direct natural answer: \"${response.text}\"",
            response.text.contains("intelligence", ignoreCase = true) || response.text.contains("computers", ignoreCase = true))
        assertFalse("Should not leak raw tool outputs", response.text.contains("TOOL="))
    }

    // Test 10: Screen understanding: Read what's on my screen
    @Test
    fun testReadScreen() = runBlocking {
        val response = interactionEngine.handleMessage(msg("Read what's on my screen."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Should summarize screen contents naturally: \"${response.text}\"",
            response.text.isNotBlank())
    }

    // Test 11: Click UI element: Click the search button
    @Test
    fun testClickSearchButton() = runBlocking {
        val response = interactionEngine.handleMessage(msg("Click the search button."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Should confirm clicking search: \"${response.text}\"",
            response.text.contains("clicked", ignoreCase = true) || response.text.contains("search", ignoreCase = true))
    }

    // Test 12: Do that again
    @Test
    fun testDoThatAgain() = runBlocking {
        val context = interactionEngine.conversationManager.contextManager.context
        context.lastSuccessfulAction = "Open YouTube"

        val response = interactionEngine.handleMessage(msg("Do that again."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Should repeat previous action: \"${response.text}\"", response.text.isNotBlank())
    }

    // Test 13: Open that app
    @Test
    fun testOpenThatApp() = runBlocking {
        val context = interactionEngine.conversationManager.contextManager.context
        context.currentApplication = "YouTube"

        val response = interactionEngine.handleMessage(msg("Open that app."))
        assertEquals(ResponseMode.SUCCESS, response.mode)
        assertTrue("Should resolve 'that app' to YouTube: \"${response.text}\"",
            response.text.contains("YouTube", ignoreCase = true))
    }

    // Test 14: Send this to John (One question clarification rule)
    @Test
    fun testClarificationJohn() = runBlocking {
        val response = interactionEngine.handleMessage(msg("Send this to John."))
        assertEquals(ResponseMode.ASK_CLARIFICATION, response.mode)
        assertTrue(response.requiresFollowUp)
        assertEquals("Which John do you mean?", response.text)
    }
}
