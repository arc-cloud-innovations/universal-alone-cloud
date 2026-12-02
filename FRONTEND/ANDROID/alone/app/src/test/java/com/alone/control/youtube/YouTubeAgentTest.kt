package com.alone.control.youtube

import android.graphics.Rect
import com.alone.control.AppTarget
import com.alone.control.ControlTask
import com.alone.control.agents.youtube.YouTubeObserver
import com.alone.control.agents.youtube.YouTubePlanner
import com.alone.control.agents.youtube.YouTubeState
import com.alone.control.android.AccessibilityController
import com.alone.control.observation.ScreenObserver
import com.alone.control.observation.UIElement
import com.alone.control.observation.UIState
import com.alone.control.planner.ActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAgentTest {

    @Test
    fun testYouTubePlannerPlanCreation() {
        val planner = YouTubePlanner()
        val task = ControlTask(
            taskId = "yt_1",
            domain = "application_control",
            application = AppTarget("YouTube", "com.google.android.youtube"),
            intent = "search_and_play",
            parameters = mapOf(
                "query" to "AI Introduction",
                "selection" to "any"
            )
        )

        val plan = planner.createPlan(task)
        assertEquals("yt_1", plan.taskId)
        assertTrue(plan.actions.isNotEmpty())

        val openAction = plan.actions[0]
        assertEquals(ActionType.OPEN_APPLICATION, openAction.type)
        assertEquals("com.google.android.youtube", openAction.target)

        val inputAction = plan.actions.find { it.type == ActionType.INPUT_TEXT }
        assertNotNull(inputAction)
        assertEquals("AI Introduction", inputAction!!.parameters["text"])

        val verifyPlayback = plan.actions.find { it.type == ActionType.VERIFY_PLAYBACK }
        assertNotNull(verifyPlayback)
    }

    @Test
    fun testYouTubeObserverSearchButtonAdaptivePriority() {
        val dummyA11y = AccessibilityController()
        val dummyScreen = ScreenObserver(dummyA11y)
        val observer = YouTubeObserver(dummyScreen)

        // Priority 1: Resource ID
        val stateWithId = UIState(
            packageName = "com.google.android.youtube",
            activityName = "MainActivity",
            elements = listOf(
                UIElement(
                    id = "com.google.android.youtube:id/menu_item_search",
                    text = null,
                    contentDescription = null,
                    className = "android.widget.ImageView",
                    packageName = "com.google.android.youtube",
                    clickable = true,
                    editable = false,
                    enabled = true,
                    selected = false,
                    bounds = Rect(900, 100, 1000, 200)
                )
            ),
            timestamp = System.currentTimeMillis()
        )
        val foundById = observer.findSearchButton(stateWithId)
        assertNotNull(foundById)
        assertEquals("com.google.android.youtube:id/menu_item_search", foundById!!.id)

        // Priority 2: Content description
        val stateWithDesc = UIState(
            packageName = "com.google.android.youtube",
            activityName = "MainActivity",
            elements = listOf(
                UIElement(
                    id = null,
                    text = null,
                    contentDescription = "Search YouTube",
                    className = "android.widget.ImageView",
                    packageName = "com.google.android.youtube",
                    clickable = true,
                    editable = false,
                    enabled = true,
                    selected = false,
                    bounds = Rect(900, 100, 1000, 200)
                )
            ),
            timestamp = System.currentTimeMillis()
        )
        val foundByDesc = observer.findSearchButton(stateWithDesc)
        assertNotNull(foundByDesc)
        assertEquals("Search YouTube", foundByDesc!!.contentDescription)
    }

    @Test
    fun testYouTubeObserverVideoResultsAndPlayerDetection() {
        val dummyA11y = AccessibilityController()
        val dummyScreen = ScreenObserver(dummyA11y)
        val observer = YouTubeObserver(dummyScreen)

        val stateWithResults = UIState(
            packageName = "com.google.android.youtube",
            activityName = "SearchResultsActivity",
            elements = listOf(
                UIElement(
                    id = "video_title",
                    text = "Introduction to Artificial Intelligence",
                    contentDescription = "Introduction to Artificial Intelligence by Stanford 12 minutes 45 seconds 1.2M views",
                    className = "android.view.ViewGroup",
                    packageName = "com.google.android.youtube",
                    clickable = true,
                    editable = false,
                    enabled = true,
                    selected = false,
                    bounds = Rect(0, 300, 1080, 800)
                )
            ),
            timestamp = System.currentTimeMillis()
        )

        val results = observer.findVideoResults(stateWithResults)
        assertEquals(1, results.size)
        assertTrue(results.first().contentDescription!!.contains("views"))

        val stateWithPlayer = UIState(
            packageName = "com.google.android.youtube",
            activityName = "WatchWhileActivity",
            elements = listOf(
                UIElement(
                    id = "player_pause_button",
                    text = null,
                    contentDescription = "Pause video",
                    className = "android.widget.ImageView",
                    packageName = "com.google.android.youtube",
                    clickable = true,
                    editable = false,
                    enabled = true,
                    selected = false,
                    bounds = Rect(500, 400, 600, 500)
                )
            ),
            timestamp = System.currentTimeMillis()
        )

        val isPlayerActive = observer.isPlayerActive(stateWithPlayer)
        assertTrue(isPlayerActive)
    }

    @Test
    fun testShortsDetectionAndHomeTabLocators() {
        val dummyA11y = AccessibilityController()
        val dummyScreen = ScreenObserver(dummyA11y)
        val observer = YouTubeObserver(dummyScreen)

        // Simulate Shorts UI (as in user screenshot)
        val shortsState = UIState(
            packageName = "com.google.android.youtube",
            activityName = "com.google.android.youtube.app.honeycomb.Shell\$HomeActivity",
            elements = listOf(
                UIElement(
                    id = "",
                    text = "Shorts",
                    contentDescription = "Shorts",
                    className = "android.widget.TextView",
                    clickable = false
                ),
                UIElement(
                    id = "",
                    text = "",
                    contentDescription = "Remix this Short along with 2.7K other remixes",
                    className = "android.view.ViewGroup",
                    clickable = true
                ),
                UIElement(
                    id = "",
                    text = "Home",
                    contentDescription = "Home",
                    className = "android.widget.Button",
                    clickable = true
                ),
                UIElement(
                    id = "",
                    text = "Close",
                    contentDescription = "Close",
                    className = "android.widget.Button",
                    clickable = true
                )
            )
        )

        assertTrue(observer.isShortsActive(shortsState))
        val homeTab = observer.findHomeTab(shortsState)
        assertNotNull(homeTab)
        assertEquals("Home", homeTab?.contentDescription)

        val closeBtn = observer.findDismissOrCloseButton(shortsState)
        assertNotNull(closeBtn)
        assertEquals("Close", closeBtn?.text)
    }

    @Test
    fun testMenuItemSearchButtonLocators() {
        val dummyA11y = AccessibilityController()
        val dummyScreen = ScreenObserver(dummyA11y)
        val observer = YouTubeObserver(dummyScreen)

        // Simulate YouTube standard action bar with menu_item_view
        val homeState = UIState(
            packageName = "com.google.android.youtube",
            elements = listOf(
                UIElement(
                    id = "com.google.android.youtube:id/menu_item_view",
                    text = "",
                    contentDescription = "Search",
                    className = "android.widget.ImageView",
                    clickable = true
                )
            )
        )

        val searchBtn = observer.findSearchButton(homeState)
        assertNotNull(searchBtn)
        assertEquals("Search", searchBtn?.contentDescription)
    }

    @Test
    fun testYouTubeStatesCompleteness() {
        // Ensure all state machine states from Prompt Section 16 are covered
        val states = YouTubeState.values().map { it.name }
        assertTrue(states.contains("IDLE"))
        assertTrue(states.contains("CHECK_APP"))
        assertTrue(states.contains("OPENING_YOUTUBE"))
        assertTrue(states.contains("YOUTUBE_OPEN"))
        assertTrue(states.contains("FIND_SEARCH"))
        assertTrue(states.contains("SEARCH_OPEN"))
        assertTrue(states.contains("ENTERING_QUERY"))
        assertTrue(states.contains("SEARCHING"))
        assertTrue(states.contains("SEARCH_RESULTS"))
        assertTrue(states.contains("SELECTING_RESULT"))
        assertTrue(states.contains("VIDEO_OPEN"))
        assertTrue(states.contains("VERIFYING_PLAYBACK"))
        assertTrue(states.contains("COMPLETED"))
        assertTrue(states.contains("FAILED"))
    }
}
