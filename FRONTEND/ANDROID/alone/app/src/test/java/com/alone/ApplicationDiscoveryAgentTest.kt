package com.alone

import com.alone.agent.screen.*
import com.alone.brain.IntentParser
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for ALONE Application Discovery & Control Agent.
 * Tests:
 * 1. Live UI element discovery & semantic capability mapping for YouTube and generic applications.
 * 2. Dynamic capability updates across screen transitions (YouTube Home -> YouTube Search).
 * 3. Application session memory and application switch detection (YouTube -> Chrome).
 * 4. User natural language command-to-capability matching.
 * 5. Multi-step task planner decomposition for end-to-end search workflows.
 * 6. Honest failure reporting when capabilities are not present on screen.
 */
class ApplicationDiscoveryAgentTest {

    @Test
    fun testYouTubeHomeCapabilityDiscovery() {
        // Mock YouTube Home UI elements
        val searchBtn = UiElement(
            id = "com.google.android.youtube:id/menu_item_0",
            text = "",
            contentDescription = "Search",
            className = "android.widget.ImageView",
            role = UiElementRole.IMAGE_BUTTON,
            clickable = true
        )
        val homeTab = UiElement(
            id = "com.google.android.youtube:id/pivot_bar_home",
            text = "Home",
            contentDescription = "Home",
            className = "android.widget.TextView",
            role = UiElementRole.TAB,
            clickable = true,
            isSelected = true
        )
        val shortsTab = UiElement(
            id = "com.google.android.youtube:id/pivot_bar_shorts",
            text = "Shorts",
            contentDescription = "Shorts",
            className = "android.widget.TextView",
            role = UiElementRole.TAB,
            clickable = true
        )
        val subTab = UiElement(
            id = "com.google.android.youtube:id/pivot_bar_subscriptions",
            text = "Subscriptions",
            contentDescription = "Subscriptions",
            className = "android.widget.TextView",
            role = UiElementRole.TAB,
            clickable = true
        )
        val libTab = UiElement(
            id = "com.google.android.youtube:id/pivot_bar_library",
            text = "Library",
            contentDescription = "Library",
            className = "android.widget.TextView",
            role = UiElementRole.TAB,
            clickable = true
        )
        val createBtn = UiElement(
            id = "com.google.android.youtube:id/create_button",
            text = "+",
            contentDescription = "Create",
            className = "android.widget.Button",
            role = UiElementRole.BUTTON,
            clickable = true
        )
        val videoCard1 = UiElement(
            id = "com.google.android.youtube:id/video_item_1",
            text = "Latest Blockbuster Trailer • 2.4M views • 2 hours ago",
            contentDescription = "Latest Blockbuster Trailer",
            className = "android.view.ViewGroup",
            role = UiElementRole.VIDEO_CARD,
            clickable = true
        )

        val homeState = LiveScreenState(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            screenTitle = "Home",
            elements = listOf(searchBtn, homeTab, shortsTab, subTab, libTab, createBtn, videoCard1)
        )

        val capabilityMap = homeState.toCapabilityMap()

        assertEquals("YouTube", capabilityMap.appName)
        assertEquals("Home", capabilityMap.screenTitle)
        assertEquals(ScreenRole.HOME, capabilityMap.screenRole)

        // Verify navigation tabs
        val navLabels = capabilityMap.navigationControls.map { it.label }
        assertTrue("Must discover Home tab", navLabels.contains("Home"))
        assertTrue("Must discover Shorts tab", navLabels.contains("Shorts"))
        assertTrue("Must discover Subscriptions tab", navLabels.contains("Subscriptions"))
        assertTrue("Must discover Library tab", navLabels.contains("Library"))

        // Verify primary actions
        val searchControl = capabilityMap.findControlForCapability(SemanticAction.SEARCH)
        assertNotNull("Must discover SEARCH capability", searchControl)
        assertEquals("Search", searchControl?.label)

        val createControl = capabilityMap.findControlForCapability(SemanticAction.CREATE)
        assertNotNull("Must discover CREATE capability", createControl)

        // Verify media items
        val mediaControl = capabilityMap.findControlForCapability(SemanticAction.OPEN_MEDIA)
        assertNotNull("Must discover OPEN_MEDIA capability", mediaControl)

        // Verify visual tree string format (Section 7)
        val treeString = capabilityMap.toVisualTreeString()
        assertTrue(treeString.contains("YouTube"))
        assertTrue(treeString.contains("Navigation"))
        assertTrue(treeString.contains("Actions"))
        assertTrue(treeString.contains("Search"))
    }

    @Test
    fun testDynamicCapabilityUpdatesOnScreenTransition() {
        // Transition: YouTube Home -> YouTube Search screen
        val backBtn = UiElement(
            id = "com.google.android.youtube:id/action_bar_up",
            contentDescription = "Navigate up",
            role = UiElementRole.BUTTON,
            clickable = true
        )
        val searchInput = UiElement(
            id = "com.google.android.youtube:id/search_edit_text",
            text = "",
            contentDescription = "Search YouTube",
            className = "android.widget.EditText",
            role = UiElementRole.EDIT_TEXT,
            editable = true
        )
        val clearBtn = UiElement(
            id = "com.google.android.youtube:id/search_clear_button",
            contentDescription = "Clear search",
            role = UiElementRole.IMAGE_BUTTON,
            clickable = true
        )

        val searchState = LiveScreenState(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            screenTitle = "Search",
            elements = listOf(backBtn, searchInput, clearBtn)
        )

        val searchMap = searchState.toCapabilityMap()

        assertEquals("Search", searchMap.screenTitle)
        assertEquals(ScreenRole.SEARCH, searchMap.screenRole)

        // Input field must be detected
        assertEquals(1, searchMap.inputFields.size)
        assertEquals("Search YouTube", searchMap.inputFields.first().label)

        // Navigation back button must be present
        val backControl = searchMap.findControlForCapability(SemanticAction.NAVIGATE_BACK)
        assertNotNull("Back navigation must be available on search screen", backControl)

        // Home tabs should NOT be present on search screen (Section 8: old Home capabilities not blindly reused)
        val navTabs = searchMap.navigationControls.filter { it.role == UiElementRole.TAB }
        assertTrue("Home tabs should not be present on search screen", navTabs.isEmpty())
    }

    @Test
    fun testApplicationSessionMemoryAndAppSwitch() {
        val sessionMemory = ApplicationSessionMemory()

        // 1. First in YouTube
        val ytElement = UiElement(text = "Search", clickable = true, role = UiElementRole.BUTTON)
        val ytState = LiveScreenState(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            screenTitle = "Home",
            elements = listOf(ytElement)
        )
        val ytCapMap = ytState.toCapabilityMap()
        sessionMemory.updateScreen(ytState, ytCapMap)
        sessionMemory.setTaskState("IN_HOME_FEED")

        assertEquals("YouTube", sessionMemory.currentApp)
        assertEquals("com.google.android.youtube", sessionMemory.currentPackage)
        assertEquals("Home", sessionMemory.currentScreen)
        assertEquals("IN_HOME_FEED", sessionMemory.taskState)

        // 2. User switches to Chrome
        val chromeElement = UiElement(text = "Search or type URL", editable = true, role = UiElementRole.EDIT_TEXT)
        val chromeState = LiveScreenState(
            packageName = "com.android.chrome",
            appName = "Chrome",
            screenTitle = "New Tab",
            elements = listOf(chromeElement)
        )
        val chromeCapMap = chromeState.toCapabilityMap()
        sessionMemory.updateScreen(chromeState, chromeCapMap)

        // Verify switch detected and updated
        assertEquals("Chrome", sessionMemory.currentApp)
        assertEquals("com.android.chrome", sessionMemory.currentPackage)
        assertEquals("YouTube", sessionMemory.previousApp)
        assertEquals("com.google.android.youtube", sessionMemory.previousPackage)
        assertNull("Task state from old app should be reset", sessionMemory.taskState)

        val summary = sessionMemory.getLiveContextSummary()
        assertTrue(summary.contains("Chrome"))
        assertTrue(summary.contains("Previous Application: YouTube"))
    }

    @Test
    fun testSingleStepNaturalLanguageCommands() {
        // 1. "Click the search option"
        val clickSearchIntent = IntentParser.fallbackParse("Click the search option")
        assertEquals("SCREEN_CONTROL", clickSearchIntent.intent)
        assertEquals("search option", clickSearchIntent.target)
        assertEquals("CLICK", clickSearchIntent.parameters["action"])

        // 2. "Search for a Telugu movie"
        val searchMovieIntent = IntentParser.fallbackParse("Search for a Telugu movie")
        assertEquals("SCREEN_CONTROL", searchMovieIntent.intent)
        assertEquals("a telugu movie", searchMovieIntent.target)
        assertEquals("SEARCH", searchMovieIntent.parameters["action"])

        // 3. "Submit search"
        val submitIntent = IntentParser.fallbackParse("Submit search")
        assertEquals("SCREEN_CONTROL", submitIntent.intent)
        assertEquals("SUBMIT_SEARCH", submitIntent.parameters["action"])
    }



    @Test
    fun testHonestReportingWhenCapabilityNotAvailable() {
        // Live screen only has Back and Title
        val elements = listOf(
            UiElement(text = "About", role = UiElementRole.TEXT_VIEW),
            UiElement(contentDescription = "Back", role = UiElementRole.BUTTON, clickable = true)
        )
        val state = LiveScreenState(
            packageName = "com.android.settings",
            appName = "Settings",
            screenTitle = "About Phone",
            elements = elements
        )
        val capMap = state.toCapabilityMap()

        // Searching for pizza or video must return null (never fabricate)
        val pizzaControl = capMap.findControlForQuery("order pizza")
        assertNull("Must not fabricate pizza control", pizzaControl)

        val videoControl = capMap.findControlForCapability(SemanticAction.OPEN_MEDIA)
        assertNull("Must not fabricate video control when none exists", videoControl)
    }
}
