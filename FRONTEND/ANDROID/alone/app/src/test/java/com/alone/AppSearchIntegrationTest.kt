package com.alone

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.alone.actions.ActionRegistry
import com.alone.assistant.router.AloneLocalCommandRouter
import com.alone.brain.AssistantContext
import com.alone.brain.IntentParser
import com.alone.brain.LocalBrain
import com.alone.brain.UserRequest
import com.alone.brain.boundary.ActionValidator
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.IntentCategory
import com.alone.naturallanguage.provider.LocalRuleLanguageProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/**
 * Validates intelligent app opening and in-app searching across ALONE components:
 * - IntentParser
 * - LocalBrain
 * - AloneLocalCommandRouter
 * - LocalRuleLanguageProvider
 * - ActionRegistry & ActionValidator
 */
class AppSearchIntegrationTest {

    private fun mockContext(): Context {
        return object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getPackageName(): String = "com.alone"
            override fun startActivity(intent: Intent?) {
                // Mock activity launch
            }
        }
    }

    @Test
    fun testActionRegistryAndValidator() {
        val registry = ActionRegistry()
        assertTrue("OPEN_AND_SEARCH must be registered", registry.isRegistered("OPEN_AND_SEARCH"))
        assertTrue("APP_SEARCH must be registered", registry.isRegistered("APP_SEARCH"))

        val allowedActions = ActionValidator.ALLOWED_ACTIONS
        assertTrue("OPEN_AND_SEARCH must be allowed", allowedActions.contains("OPEN_AND_SEARCH"))
        assertTrue("APP_SEARCH must be allowed", allowedActions.contains("APP_SEARCH"))
    }

    @Test
    fun testIntentParserOpenAndSearchVariations() {
        // Pattern 1: Open YouTube and search for Telugu movies
        val intent1 = IntentParser.fallbackParse("Open YouTube and search for Telugu movies")
        assertEquals("APP_SEARCH", intent1.intent)
        assertEquals("YouTube", intent1.target)
        assertEquals("Telugu movies", intent1.parameters["query"])

        // Pattern 2: Open YouTube search for Telugu movies
        val intent2 = IntentParser.fallbackParse("Open YouTube search for Telugu movies")
        assertEquals("APP_SEARCH", intent2.intent)
        assertEquals("YouTube", intent2.target)
        assertEquals("Telugu movies", intent2.parameters["query"])

        // Pattern 3: Open Google search for Telugu movies
        val intent3 = IntentParser.fallbackParse("Open Google search for Telugu movies")
        assertEquals("APP_SEARCH", intent3.intent)
        assertEquals("Google", intent3.target)
        assertEquals("Telugu movies", intent3.parameters["query"])

        // Pattern 4: Search Telugu movies on YouTube
        val intent4 = IntentParser.fallbackParse("Search Telugu movies on YouTube")
        assertEquals("APP_SEARCH", intent4.intent)
        assertEquals("YouTube", intent4.target)
        assertEquals("Telugu movies", intent4.parameters["query"])

        // Pattern 5: Google search Telugu movies
        val intent5 = IntentParser.fallbackParse("Google search Telugu movies")
        assertEquals("APP_SEARCH", intent5.intent)
        assertEquals("Google", intent5.target)
        assertEquals("Telugu movies", intent5.parameters["query"])
    }

    @Test
    fun testLocalBrainOpenAndSearch() = runBlocking {
        val brain = LocalBrain()
        val request = UserRequest("Open YouTube and search for Telugu movies")
        val context = AssistantContext(rawQuery = "Open YouTube and search for Telugu movies")

        val plan = brain.understand(request, context)
        assertTrue(plan.isAllowed)
        assertEquals("OPEN_AND_SEARCH", plan.targetIntent)
        assertTrue(plan.targetParameter.contains("YouTube"))
        assertTrue(plan.targetParameter.contains("Telugu movies"))
        assertTrue(plan.steps.any { it.contains("YouTube") })
        assertTrue(plan.steps.any { it.contains("Telugu movies") })

        val response = brain.executeConversation(request, context)
        assertFalse(response.isError)
        assertTrue(response.text.contains("YouTube"))
        assertTrue(response.text.contains("Telugu movies"))
    }

    @Test
    fun testAloneLocalCommandRouterCompoundCommands() {
        val router = AloneLocalCommandRouter(mockContext())

        // 1. Open YouTube and search for Telugu movies
        val result1 = router.routeAndExecute("Open YouTube and search for Telugu movies")
        assertTrue("Expected handled compound search", result1.handled)
        assertTrue("Expected success", result1.success)
        assertEquals("OPEN_AND_SEARCH", result1.actionType)
        assertEquals("YouTube", result1.target)
        assertTrue(result1.spokenResponse.contains("YouTube", ignoreCase = true))
        assertTrue(result1.spokenResponse.contains("Telugu movies", ignoreCase = true))

        // 2. Open Google search for Telugu movies
        val result2 = router.routeAndExecute("Open Google search for Telugu movies")
        assertTrue("Expected handled compound search", result2.handled)
        assertTrue("Expected success", result2.success)
        assertEquals("OPEN_AND_SEARCH", result2.actionType)
        assertEquals("Google", result2.target)
        assertTrue(result2.spokenResponse.contains("Google", ignoreCase = true))
        assertTrue(result2.spokenResponse.contains("Telugu movies", ignoreCase = true))

        // 3. Search Telugu movies on YouTube
        val result3 = router.routeAndExecute("Search Telugu movies on YouTube")
        assertTrue("Expected handled compound search", result3.handled)
        assertTrue("Expected success", result3.success)
        assertEquals("OPEN_AND_SEARCH", result3.actionType)
        assertEquals("YouTube", result3.target)
        assertTrue(result3.spokenResponse.contains("YouTube", ignoreCase = true))
        assertTrue(result3.spokenResponse.contains("Telugu movies", ignoreCase = true))
    }

    @Test
    fun testLocalRuleLanguageProviderMultiStepSearch() = runBlocking {
        val provider = LocalRuleLanguageProvider()
        val context = ConversationContext()

        // 1. Open YouTube and search for Telugu movies
        val intent1 = provider.understand("Open YouTube and search for Telugu movies", context)
        assertEquals(IntentCategory.MULTI_STEP_TASK, intent1.category)
        assertEquals("YouTube", intent1.targetApp)
        assertEquals("Telugu movies", intent1.targetQuery)

        val plan1 = provider.plan(intent1, context)
        assertEquals(3, plan1.steps.size)
        assertEquals("open_app", plan1.steps[0].toolName)
        assertEquals("find_ui_element", plan1.steps[1].toolName)
        assertEquals("type_text", plan1.steps[2].toolName)
        assertEquals("Telugu movies", plan1.steps[2].parameters["text"])

        // 2. Open Google search for Telugu movies
        val intent2 = provider.understand("Open Google search for Telugu movies", context)
        assertEquals(IntentCategory.MULTI_STEP_TASK, intent2.category)
        assertEquals("Google", intent2.targetApp)
        assertEquals("Telugu movies", intent2.targetQuery)

        // 3. Search Telugu movies on YouTube
        val intent3 = provider.understand("Search Telugu movies on YouTube", context)
        assertEquals(IntentCategory.MULTI_STEP_TASK, intent3.category)
        assertEquals("YouTube", intent3.targetApp)
        assertEquals("Telugu movies", intent3.targetQuery)
    }

    @Test
    fun testModel1NormalizedActionPlanForOpenYouTubeAndSearchTeluguMovies() = runBlocking {
        val brain = LocalBrain()
        val request = UserRequest("Open YouTube and search for Telugu movies")
        val plan = brain.createActionPlan(request)

        // Section 21 Verification Requirements:
        // application = YouTube
        assertEquals("YouTube", plan.targetApp)
        // query = Telugu movies
        assertEquals("Telugu movies", plan.targetQuery)
        // step count > 1 (specifically 9 normalized steps)
        assertTrue("Step count must be > 1, got ${plan.steps.size}", plan.steps.size > 1)
        assertEquals(9, plan.steps.size)

        // Step 1: OPEN_APPLICATION exists
        val step1 = plan.steps[0]
        assertEquals("open_application", step1.toolName)
        assertEquals("YouTube", step1.parameters["application"])
        assertEquals("OPEN_APPLICATION", step1.actionType)
        assertEquals("package_active", step1.verificationStrategy)

        // Step 2: WAIT_FOR_APPLICATION exists
        val step2 = plan.steps[1]
        assertEquals("wait_for_application", step2.toolName)
        assertEquals("YouTube", step2.parameters["application"])
        assertEquals("WAIT_FOR_APPLICATION", step2.actionType)

        // Step 3: OBSERVE_SCREEN exists
        val step3 = plan.steps[2]
        assertEquals("observe_screen", step3.toolName)
        assertTrue(step3.requiresObservation)

        // Step 4: LOCATE_SEARCH_CONTROL / find_ui_element exists
        val step4 = plan.steps[3]
        assertEquals("find_ui_element", step4.toolName)
        assertEquals("search", step4.parameters["target"])

        // Step 5: ACTIVATE_SEARCH_CONTROL / activate_ui_element exists
        val step5 = plan.steps[4]
        assertEquals("activate_ui_element", step5.toolName)
        assertEquals("search", step5.parameters["target"])

        // Step 6: TYPE_TEXT contains "Telugu movies"
        val step6 = plan.steps[5]
        assertEquals("type_text", step6.toolName)
        assertEquals("Telugu movies", step6.parameters["text"])
        assertEquals("TYPE_TEXT", step6.actionType)

        // Step 7: SUBMIT_SEARCH exists
        val step7 = plan.steps[6]
        assertEquals("submit_search", step7.toolName)
        assertEquals("SUBMIT_SEARCH", step7.actionType)

        // Step 8: OBSERVE_SCREEN exists
        val step8 = plan.steps[7]
        assertEquals("observe_screen", step8.toolName)
        assertTrue(step8.requiresObservation)

        // Step 9: VERIFY exists and verifies search results
        val step9 = plan.steps[8]
        assertEquals("verify_search", step9.toolName)
        assertEquals("Telugu movies", step9.parameters["query"])
        assertEquals("verify_search", step9.verificationStrategy)

        // Contract verification: every step must have actionId, actionType, status
        for (step in plan.steps) {
            assertTrue("Action ID must not be blank", step.actionId.isNotBlank())
            assertTrue("Action Type must not be blank", step.actionType.isNotBlank())
            assertEquals("pending", step.status)
        }
    }

    @Test
    fun testRealWorldMultiAppCommandPatterns() = runBlocking {
        val brain = LocalBrain()

        val testCases = listOf(
            Triple("Open YouTube and search for Telugu movies.", "YouTube", "Telugu movies"),
            Triple("Open Chrome and search for artificial intelligence.", "Chrome", "artificial intelligence"),
            Triple("Open Google Maps and search for restaurants.", "Google Maps", "restaurants"),
            Triple("Open Play Store and search for WhatsApp.", "Play Store", "WhatsApp"),
            Triple("Search for Telugu movies on YouTube.", "YouTube", "Telugu movies"),
            Triple("Search for restaurants in Hyderabad on Google Maps.", "Google Maps", "restaurants in Hyderabad"),
            Triple("Open Spotify and search for Arijit Singh.", "Spotify", "Arijit Singh")
        )

        for ((command, expectedApp, expectedQuery) in testCases) {
            val req = UserRequest(command)
            val plan = brain.createActionPlan(req)

            assertEquals("Failed app matching for '$command'", expectedApp, plan.targetApp)
            assertEquals("Failed query matching for '$command'", expectedQuery, plan.targetQuery)
            assertEquals("Expected 9-step plan for '$command'", 9, plan.steps.size)
            assertEquals("open_application", plan.steps[0].toolName)
            assertEquals("wait_for_application", plan.steps[1].toolName)
            assertEquals("type_text", plan.steps[5].toolName)
            assertEquals(expectedQuery, plan.steps[5].parameters["text"])
            assertEquals("submit_search", plan.steps[6].toolName)
            assertEquals("verify_search", plan.steps[8].toolName)
        }
    }
}
