package com.alone

import com.alone.actions.ActionResult
import com.alone.agent.screen.*
import com.alone.brain.StructuredIntent
import com.alone.brain.response.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Comprehensive test suite for ALONE Natural Conversation & Response Agent.
 * Tests:
 * 1. Short, conversational, JARVIS-style deterministic responses.
 * 2. Context-aware in-app and YouTube responses ("Done. I searched YouTube for Telugu movies.", "Opening it.").
 * 3. Honest failure and permission explanations without fabricating success.
 * 4. Elimination of robotic system logs and raw IDs.
 * 5. Short-term conversational context and follow-up understanding ("Open the first one", "Turn it off").
 * 6. Internal execution trace recording.
 */
class NaturalResponseEngineTest {

    @Test
    fun testSimpleCommandResponsesAreConciseAndNatural() {
        // Wi-Fi enabled
        val wifiOnContext = ResponseContext(
            userRequest = "Turn on Wi-Fi",
            intent = StructuredIntent(intent = "DEVICE_CONTROL", target = "WiFiTool", parameters = mapOf("action" to "TURN_ON")),
            result = ActionResult(success = true, action = "DEVICE_CONTROL", message = "Wi-Fi enabled"),
            verified = true
        )
        assertEquals("Done. Wi-Fi is on.", NaturalResponseEngine.generateResponse(wifiOnContext))

        // Wi-Fi disabled
        val wifiOffContext = ResponseContext(
            userRequest = "Turn off Wi-Fi",
            intent = StructuredIntent(intent = "DEVICE_CONTROL", target = "WiFiTool", parameters = mapOf("action" to "TURN_OFF")),
            result = ActionResult(success = true, action = "DEVICE_CONTROL", message = "Wi-Fi disabled"),
            verified = true
        )
        assertEquals("Done. Wi-Fi is off.", NaturalResponseEngine.generateResponse(wifiOffContext))

        // Bluetooth
        val btOnContext = ResponseContext(
            userRequest = "Turn on Bluetooth",
            intent = StructuredIntent(intent = "DEVICE_CONTROL", target = "BluetoothTool", parameters = mapOf("action" to "TURN_ON")),
            result = ActionResult(success = true, action = "DEVICE_CONTROL", message = "Bluetooth enabled"),
            verified = true
        )
        assertEquals("Done. Bluetooth is on.", NaturalResponseEngine.generateResponse(btOnContext))

        // Flashlight
        val flashContext = ResponseContext(
            userRequest = "Turn on flashlight",
            intent = StructuredIntent(intent = "FLASHLIGHT_CONTROL", target = "ON"),
            result = ActionResult(success = true, action = "FLASHLIGHT_CONTROL", message = "Flashlight on"),
            verified = true
        )
        assertEquals("Flashlight is on.", NaturalResponseEngine.generateResponse(flashContext))

        // Screenshot
        val shotContext = ResponseContext(
            userRequest = "Take screenshot",
            intent = StructuredIntent(intent = "DEVICE_CONTROL", target = "ScreenshotTool", parameters = mapOf("action" to "TAKE_SCREENSHOT")),
            result = ActionResult(success = true, action = "DEVICE_CONTROL", message = "Screenshot saved"),
            verified = true
        )
        assertEquals("Screenshot taken.", NaturalResponseEngine.generateResponse(shotContext))

        // Volume down
        val volContext = ResponseContext(
            userRequest = "Turn the volume down",
            intent = StructuredIntent(intent = "DEVICE_CONTROL", target = "VolumeTool", parameters = mapOf("action" to "DECREASE")),
            result = ActionResult(success = true, action = "DEVICE_CONTROL", message = "Volume lowered"),
            verified = true
        )
        assertEquals("Done.", NaturalResponseEngine.generateResponse(volContext))

        // Open YouTube
        val openApp = ResponseContext(
            userRequest = "Open YouTube",
            intent = StructuredIntent(intent = "OPEN_APPLICATION", target = "YouTube"),
            result = ActionResult(success = true, action = "OPEN_APPLICATION", message = "YouTube opened"),
            verified = true
        )
        assertEquals("Opening YouTube.", NaturalResponseEngine.generateResponse(openApp))
    }

    @Test
    fun testContextAwareInAppResponses() {
        // In-app search on YouTube
        val ytSearchContext = ResponseContext(
            userRequest = "Search for Telugu movies",
            intent = StructuredIntent(intent = "APP_SEARCH", target = "Telugu movies"),
            result = ActionResult(success = true, action = "APP_SEARCH", message = "Found results"),
            verified = true,
            currentApp = "YouTube",
            currentScreen = "Search Results",
            screenRole = ScreenRole.SEARCH_RESULTS,
            activeQuery = "Telugu movies"
        )
        assertEquals("Done. I searched YouTube for Telugu movies.", NaturalResponseEngine.generateResponse(ytSearchContext))

        // Tapping first video ("Open the first one")
        val openFirstVideoContext = ResponseContext(
            userRequest = "Open the first one",
            intent = StructuredIntent(intent = "SCREEN_CONTROL", target = "first video", parameters = mapOf("action" to "CLICK", "ordinal" to 0)),
            result = ActionResult(success = true, action = "CLICK", message = "Tapped video"),
            verified = true,
            currentApp = "YouTube"
        )
        assertEquals("Opening it.", NaturalResponseEngine.generateResponse(openFirstVideoContext))

        // Finding search control ("Click search")
        val clickSearchContext = ResponseContext(
            userRequest = "Click search",
            intent = StructuredIntent(intent = "SCREEN_CONTROL", target = "search", parameters = mapOf("action" to "CLICK")),
            result = ActionResult(success = true, action = "CLICK", message = "Tapped search"),
            verified = true,
            currentApp = "YouTube"
        )
        assertEquals("I found it.", NaturalResponseEngine.generateResponse(clickSearchContext))

        // "What is this?" on YouTube home
        val explainHome = ResponseContext(
            userRequest = "What is this?",
            intent = StructuredIntent(intent = "SCREEN_QUERY", parameters = mapOf("action" to "EXPLAIN_SCREEN")),
            result = ActionResult(success = true, action = "SCREEN_QUERY", message = ""),
            verified = true,
            currentApp = "YouTube",
            currentScreen = "Home",
            screenRole = ScreenRole.HOME
        )
        assertEquals("This is YouTube's Home screen.", NaturalResponseEngine.generateResponse(explainHome))

        // "What is this?" on video playback
        val explainVideo = ResponseContext(
            userRequest = "What's happening on this screen?",
            intent = StructuredIntent(intent = "SCREEN_QUERY", parameters = mapOf("action" to "EXPLAIN_SCREEN")),
            result = ActionResult(success = true, action = "SCREEN_QUERY", message = ""),
            verified = true,
            currentApp = "YouTube",
            screenRole = ScreenRole.MEDIA_VIEW
        )
        assertEquals("You're watching a video on YouTube.", NaturalResponseEngine.generateResponse(explainVideo))
    }

    @Test
    fun testHonestFailureReporting() {
        // Element not found
        val notFoundContext = ResponseContext(
            userRequest = "Click the search option",
            intent = StructuredIntent(intent = "SCREEN_CONTROL", target = "search"),
            result = ActionResult(success = false, action = "CLICK", message = "I couldn't find \"search\" on the current screen."),
            verified = false,
            currentApp = "YouTube"
        )
        val resp1 = NaturalResponseEngine.generateResponse(notFoundContext)
        assertEquals("I couldn't find \"search\" on the current screen.", resp1)

        // Action not verified
        val unverifiedContext = ResponseContext(
            userRequest = "Open Chrome",
            intent = StructuredIntent(intent = "OPEN_APPLICATION", target = "Chrome"),
            result = ActionResult(success = true, action = "OPEN_APPLICATION", message = "Chrome launched"),
            verified = false
        )
        val resp2 = NaturalResponseEngine.generateResponse(unverifiedContext)
        assertTrue(resp2.contains("I couldn't complete that action") || resp2.contains("couldn't"))
    }

    @Test
    fun testNoRoboticLogsLeakToUser() {
        val roboticContext = ResponseContext(
            userRequest = "Tap button",
            intent = StructuredIntent(intent = "UNKNOWN"),
            result = ActionResult(success = true, action = "CUSTOM", message = "CLICK operation completed. AccessibilityNodeInfo[id=com.google.android.youtube:id/btn]"),
            verified = true
        )
        val response = NaturalResponseEngine.generateResponse(roboticContext)
        assertFalse("Must not contain AccessibilityNodeInfo", response.contains("AccessibilityNodeInfo"))
        assertFalse("Must not contain view ID", response.contains("com.google.android.youtube"))
        assertFalse("Must not contain CLICK operation completed", response.contains("CLICK operation completed"))
    }

    @Test
    fun testFollowUpUnderstandingInConversationContext() {
        val context = ConversationContext.instance
        context.clear()

        val videoCard1 = UiElement(
            text = "Telugu Blockbuster 2026 Trailer",
            contentDescription = "Telugu Blockbuster 2026 Trailer",
            role = UiElementRole.VIDEO_CARD,
            clickable = true
        )
        val liveState = LiveScreenState(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            screenTitle = "Search",
            elements = listOf(videoCard1)
        )
        context.syncWithScreen(liveState)

        // 1. "Open the first one" resolves to first video
        val followUpIntent = context.resolveFollowUp("Open the first one", liveState)
        assertNotNull(followUpIntent)
        assertEquals("SCREEN_CONTROL", followUpIntent?.intent)
        assertEquals(0, followUpIntent?.parameters?.get("ordinal"))

        // 2. "What is this?" resolves to EXPLAIN_SCREEN
        val explainIntent = context.resolveFollowUp("What is this?", liveState)
        assertNotNull(explainIntent)
        assertEquals("SCREEN_QUERY", explainIntent?.intent)
        assertEquals("EXPLAIN_SCREEN", explainIntent?.parameters?.get("action"))

        // 3. "Turn it off" resolves to last targeted tool
        context.lastStructuredIntent = StructuredIntent(intent = "DEVICE_CONTROL", target = "FlashlightTool")
        val turnOffIntent = context.resolveFollowUp("Turn it off", liveState)
        assertNotNull(turnOffIntent)
        assertEquals("DEVICE_CONTROL", turnOffIntent?.intent)
        assertEquals("FlashlightTool", turnOffIntent?.target)
        assertEquals("TURN_OFF", turnOffIntent?.parameters?.get("action"))
    }

    @Test
    fun testExecutionTraceRecordedInDebugLogger() {
        val trace = ExecutionTrace(
            userIntent = "APP_SEARCH",
            brainDecision = "PLAN_AND_EXECUTE",
            taskPlan = "APP_SEARCH",
            selectedTool = "ApplicationDiscoveryAgent",
            currentApp = "YouTube",
            currentScreen = "Search Results",
            discoveredElement = "Search Input",
            action = "SEARCH",
            result = "SUCCESS",
            verification = "VERIFIED",
            generatedResponse = "Done. I searched YouTube for Telugu movies."
        )

        ConversationDebugLogger.logTrace(trace)
        val recent = ConversationDebugLogger.getRecentTraces()
        assertTrue(recent.any { it.generatedResponse == "Done. I searched YouTube for Telugu movies." })
    }
}
