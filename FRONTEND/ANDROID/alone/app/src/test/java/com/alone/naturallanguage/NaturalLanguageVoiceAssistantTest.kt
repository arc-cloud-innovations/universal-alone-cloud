package com.alone.naturallanguage

import com.alone.naturallanguage.models.ActionResult
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.IntentCategory
import com.alone.naturallanguage.models.UserIntent
import com.alone.naturallanguage.provider.LocalRuleLanguageProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit test suite for ALONE Natural Language Voice Assistant.
 * Validates conversation, app launching variations, device info, multi-step actions,
 * contextual references, ambiguity clarification, and graceful failure handling.
 */
class NaturalLanguageVoiceAssistantTest {

    private lateinit var languageProvider: LocalRuleLanguageProvider
    private lateinit var naturalLanguageEngine: NaturalLanguageEngine
    private lateinit var conversationContext: ConversationContext

    @Before
    fun setUp() {
        languageProvider = LocalRuleLanguageProvider()
        naturalLanguageEngine = NaturalLanguageEngine(languageProvider = languageProvider)
        conversationContext = naturalLanguageEngine.conversationManager.contextManager.context
    }

    // 1. Conversation Test Cases
    @Test
    fun testConversationalQueries() = runBlocking {
        val testPhrases = listOf(
            "How are you?",
            "What can you do?",
            "Tell me something interesting."
        )

        for (phrase in testPhrases) {
            val result = naturalLanguageEngine.processUserRequest(phrase)
            assertTrue("Expected DirectResponse for \"$phrase\"", result is NlpResult.DirectResponse)
            val direct = result as NlpResult.DirectResponse
            assertTrue("Response should not be empty", direct.text.isNotBlank())
            assertFalse("Conversational response should not leak JSON", direct.text.contains("{"))
            assertFalse("Conversational response should not leak internal tags", direct.text.contains("TOOL="))
        }
    }

    // 2. App Opening Variations
    @Test
    fun testAppOpeningVariations() = runBlocking {
        val variations = listOf(
            "Open YouTube.",
            "Can you launch YouTube?",
            "Go to YouTube.",
            "Let's watch something on YouTube",
            "Launch YouTube for me"
        )

        for (phrase in variations) {
            val intent = languageProvider.understand(phrase, conversationContext)
            assertEquals("Expected OPEN_APP category for \"$phrase\"", IntentCategory.OPEN_APP, intent.category)
            assertEquals("Expected target app YouTube for \"$phrase\"", "YouTube", intent.targetApp)
            assertTrue("App open should require action", intent.requiresAction)
        }
    }

    // 3. Device Information Test Cases
    @Test
    fun testDeviceInformationQueries() = runBlocking {
        val batteryQueries = listOf(
            "What's my battery level?",
            "How much battery do I have?",
            "Check battery status"
        )

        for (query in batteryQueries) {
            val intent = languageProvider.understand(query, conversationContext)
            assertEquals("Expected DEVICE_INFORMATION category for \"$query\"", IntentCategory.DEVICE_INFORMATION, intent.category)
            assertTrue("Device info should require action", intent.requiresAction)

            val plan = languageProvider.plan(intent, conversationContext)
            assertTrue("Plan should contain get_battery tool", plan.steps.any { it.toolName == "get_battery" })

            val mockResult = ActionResult.success("get_battery", "Battery level is 82%", data = 82)
            val speech = languageProvider.generateResponse(query, mockResult, conversationContext)
            assertEquals("You're at 82% battery.", speech)
        }
    }

    // 4. Multi-Step Action Planning
    @Test
    fun testMultiStepActionPlan() = runBlocking {
        val multiStepQuery = "Open YouTube and search for relaxing Telugu music"
        val intent = languageProvider.understand(multiStepQuery, conversationContext)

        assertEquals("Expected MULTI_STEP_TASK category", IntentCategory.MULTI_STEP_TASK, intent.category)
        assertEquals("Target app should be YouTube", "YouTube", intent.targetApp)
        assertEquals("Target query should match", "relaxing Telugu music", intent.targetQuery)

        val plan = languageProvider.plan(intent, conversationContext)
        assertEquals("Plan goal should describe task", "Open YouTube and search for relaxing Telugu music", plan.goal)
        assertTrue("Multi-step plan requires screen observation", plan.requiresScreenObservation)
        assertEquals("Plan should have 3 sequential steps", 3, plan.steps.size)

        assertEquals("Step 1 must be open_app", "open_app", plan.steps[0].toolName)
        assertEquals("Step 2 must be find_ui_element", "find_ui_element", plan.steps[1].toolName)
        assertEquals("Step 3 must be type_text", "type_text", plan.steps[2].toolName)
        assertEquals("Step 3 must carry query parameter", "relaxing Telugu music", plan.steps[2].parameters["text"])
    }

    // 5. Context Maintenance & Reference Resolution
    @Test
    fun testContextualReferenceResolution() = runBlocking {
        // Step 1: User says "Open YouTube"
        val turn1 = naturalLanguageEngine.processUserRequest("Open YouTube")
        assertTrue("Turn 1 should produce a plan", turn1 is NlpResult.ExecutePlan)
        assertEquals("YouTube", conversationContext.currentApp)

        // Step 2: User says "Search for Telugu songs"
        conversationContext.recentSearchResults.addAll(
            listOf("Telugu melody song 1", "Telugu relaxing acoustic", "Telugu folk beat")
        )

        // Step 3: User says "Play the second one"
        val intentTurn3 = languageProvider.understand("Play the second one", conversationContext)
        assertEquals("Expected MEDIA_CONTROL category for reference follow-up", IntentCategory.MEDIA_CONTROL, intentTurn3.category)
        assertEquals("Reference should resolve to second search result", "Telugu relaxing acoustic", intentTurn3.targetQuery)

        val planTurn3 = languageProvider.plan(intentTurn3, conversationContext)
        assertTrue("Plan should target the resolved item", planTurn3.steps.any { it.parameters["target"] == "Telugu relaxing acoustic" })
    }

    // 6. Ambiguity & Clarification
    @Test
    fun testAmbiguityAndClarification() = runBlocking {
        val ambiguousQuery = "Send a message to John."
        val result = naturalLanguageEngine.processUserRequest(ambiguousQuery)

        assertTrue("Expected ClarificationNeeded for ambiguous contact", result is NlpResult.ClarificationNeeded)
        val clarification = result as NlpResult.ClarificationNeeded
        assertTrue("Clarification question should ask which John", clarification.question.contains("Which one"))
    }

    // 7. Graceful Failure Handling
    @Test
    fun testGracefulFailure() = runBlocking {
        val failedResult = ActionResult.failure(
            action = "open_app",
            errorReason = "Application \"UninstalledApp\" is not installed on this device."
        )

        val speech = languageProvider.generateResponse(
            request = "Open UninstalledApp",
            result = failedResult,
            context = conversationContext
        )

        assertFalse("Failure response must not claim success", speech.contains("is open"))
        assertFalse("Failure response must not claim success", speech.contains("Done."))
        assertTrue("Failure response should give helpful explanation", speech.contains("isn't available"))
    }
}
