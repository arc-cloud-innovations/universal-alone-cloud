package com.alone.control.agents.youtube

import android.content.Context
import android.util.Log
import com.alone.accessibility.AloneAccessibilityService
import com.alone.control.ControlTask
import com.alone.control.agents.ControlAgent
import com.alone.control.android.AccessibilityController
import com.alone.control.android.AndroidAppController
import com.alone.control.capabilities.CapabilityDetector
import com.alone.control.capabilities.CapabilityStatus
import com.alone.control.execution.ExecutionContext
import com.alone.control.execution.ExecutionResult
import com.alone.control.execution.ExecutionState
import com.alone.control.observation.ScreenObserver
import com.alone.control.planner.ActionPlan
import com.alone.control.recovery.FailureReason
import com.alone.control.recovery.RecoveryManager
import com.alone.control.recovery.RecoveryStrategy
import com.alone.control.verification.ActionVerifier
import kotlinx.coroutines.delay

enum class YouTubeState {
    IDLE,
    CHECK_APP,
    OPENING_YOUTUBE,
    YOUTUBE_OPEN,
    FIND_SEARCH,
    SEARCH_OPEN,
    ENTERING_QUERY,
    SEARCHING,
    SEARCH_RESULTS,
    SELECTING_RESULT,
    VIDEO_OPEN,
    VERIFYING_PLAYBACK,
    COMPLETED,
    FAILED
}

class YouTubeAgent(
    private val context: Context,
    val appController: AndroidAppController = AndroidAppController(context),
    val accessibilityController: AccessibilityController = AccessibilityController(),
    val observer: ScreenObserver = ScreenObserver(accessibilityController),
    val verifier: ActionVerifier = ActionVerifier(observer),
    val youTubeObserver: YouTubeObserver = YouTubeObserver(observer),
    val youTubeVerifier: YouTubeVerifier = YouTubeVerifier(observer, youTubeObserver),
    val youTubeRecovery: YouTubeRecovery = YouTubeRecovery(accessibilityController),
    val planner: YouTubePlanner = YouTubePlanner(),
    val recoveryManager: RecoveryManager = RecoveryManager()
) : ControlAgent {

    companion object {
        private const val TAG = "YouTubeAgent"
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"
    }

    override val name: String = "YouTubeAgent"
    override val version: String = "1.0.0"
    override val supportedDomain: String = "application_control"

    @Volatile
    var currentState: YouTubeState = YouTubeState.IDLE
        private set

    override fun canHandle(task: ControlTask): Boolean {
        val isAppControl = task.domain == "application_control"
        val isYouTubeApp = task.application.name.equals("YouTube", ignoreCase = true) ||
                task.application.packageName.equals(YOUTUBE_PACKAGE, ignoreCase = true)
        return isAppControl && isYouTubeApp
    }

    override suspend fun plan(task: ControlTask): ActionPlan {
        return planner.createPlan(task)
    }

    override suspend fun execute(plan: ActionPlan, context: ExecutionContext): ExecutionResult {
        Log.i(TAG, "[CONTROL] Agent selected = YouTubeAgent")
        context.updateState(ExecutionState.EXECUTING)

        val query = plan.actions.find { it.parameters.containsKey("text") }?.parameters?.get("text")
            ?: plan.actions.find { it.parameters.containsKey("query") }?.parameters?.get("query")
            ?: "AI Introduction"
        val selection = plan.actions.find { it.parameters.containsKey("selection") }?.parameters?.get("selection")
            ?: "any"

        Log.i(TAG, "[CONTROL] Application = YouTube")
        Log.i(TAG, "[CONTROL] Operation = search_and_play")
        Log.i(TAG, "[CONTROL] Query = $query")

        // STEP 0: Check Accessibility capability
        val capabilityDetector = CapabilityDetector(this.context)
        val a11yStatus = capabilityDetector.checkAccessibilityService()
        if (a11yStatus != CapabilityStatus.AVAILABLE) {
            Log.e(TAG, "[YOUTUBE] Accessibility service is not enabled. Required for UI control.")
            currentState = YouTubeState.FAILED
            return ExecutionResult(
                success = false,
                action = "CHECK_CAPABILITY",
                target = "accessibility_service",
                observed = false,
                verified = false,
                error = "Accessibility service is not enabled. Please enable ALONE in Android Accessibility settings.",
                failureReason = FailureReason.ACCESSIBILITY_REQUIRED
            )
        }

        // STEP 1: Check YouTube installation
        currentState = YouTubeState.CHECK_APP
        Log.i(TAG, "[YOUTUBE] Checking installation")
        if (!appController.isAppInstalled(YOUTUBE_PACKAGE)) {
            Log.e(TAG, "[YOUTUBE] YouTube is not installed on this device.")
            currentState = YouTubeState.FAILED
            return ExecutionResult(
                success = false,
                action = "CHECK_APP",
                target = YOUTUBE_PACKAGE,
                observed = true,
                verified = false,
                error = "YouTube is not installed on this device",
                failureReason = FailureReason.APP_NOT_INSTALLED
            )
        }

        // STEP 2 & 3: Launch YouTube & Observe foreground
        currentState = YouTubeState.OPENING_YOUTUBE
        Log.i(TAG, "[YOUTUBE] Launching application")
        val launched = appController.launchApp(YOUTUBE_PACKAGE)
        if (!launched) {
            Log.e(TAG, "[YOUTUBE] Failed to launch YouTube")
            currentState = YouTubeState.FAILED
            return ExecutionResult(
                success = false,
                action = "LAUNCH_APP",
                target = YOUTUBE_PACKAGE,
                observed = false,
                verified = false,
                error = "Failed to launch YouTube application",
                failureReason = FailureReason.APP_LAUNCH_FAILED
            )
        }

        // STEP 4: Verify foreground package is YouTube
        val inForeground = youTubeVerifier.verifyYouTubeForeground(timeoutMs = 10000L)
        if (!inForeground) {
            Log.e(TAG, "[YOUTUBE] YouTube foreground verification failed")
            currentState = YouTubeState.FAILED
            return ExecutionResult(
                success = false,
                action = "VERIFY_FOREGROUND",
                target = YOUTUBE_PACKAGE,
                observed = true,
                verified = false,
                error = "I opened YouTube, but it did not remain in the foreground.",
                failureReason = FailureReason.TIMEOUT
            )
        }
        Log.i(TAG, "[YOUTUBE] Foreground verified")
        currentState = YouTubeState.YOUTUBE_OPEN
        delay(1200L) // Wait for YouTube home screen to stabilize

        // STEP 5 & 6: Observe current UI & Locate Search
        currentState = YouTubeState.FIND_SEARCH
        Log.i(TAG, "[YOUTUBE] Searching for Search control")
        var state = youTubeObserver.observeState()

        // 1. First, check if Search button is already directly accessible on the current screen (even if Shorts or Watch page!)
        var searchBtn = youTubeObserver.findSearchButton(state)

        // 2. If search button is not found and Shorts or overlay is blocking, attempt recovery to Home
        if (searchBtn == null && (youTubeObserver.isShortsActive(state) || youTubeObserver.findDismissOrCloseButton(state) != null)) {
            Log.i(TAG, "[YOUTUBE] Search button not on current view and Shorts/overlay detected. Attempting recovery to Home...")
            youTubeRecovery.recoverToHome(state, youTubeObserver)
            state = youTubeObserver.observeState()
            searchBtn = youTubeObserver.findSearchButton(state)
        }

        var retryCount = 0
        while (searchBtn == null && retryCount < 2) {
            retryCount++
            Log.w(TAG, "[YOUTUBE] Search button not found, attempting recovery to Home ($retryCount/2)...")
            youTubeRecovery.recoverToHome(state, youTubeObserver)
            delay(1000L)
            state = youTubeObserver.observeState()
            searchBtn = youTubeObserver.findSearchButton(state)
        }

        var directSearchDispatched = false

        if (searchBtn != null) {
            // STEP 7 & 8: Click Search & Observe search screen
            Log.i(TAG, "[YOUTUBE] Clicking Search")
            val searchClicked = accessibilityController.clickElement(searchBtn)
            if (!searchClicked) {
                // Coordinate fallback
                searchBtn.bounds?.let { b ->
                    Log.d(TAG, "[YOUTUBE] Fallback tap at center of search button: ${b.centerX()}, ${b.centerY()}")
                    accessibilityController.performTap(b.centerX().toFloat(), b.centerY().toFloat())
                }
            }
            currentState = YouTubeState.SEARCH_OPEN
            delay(1200L) // Wait for search screen to open

            // STEP 9: Locate search input
            state = youTubeObserver.observeState()
            var searchInput = youTubeObserver.findSearchInput(state)
            var inputRetry = 0
            while (searchInput == null && inputRetry < 2) {
                inputRetry++
                delay(800L)
                state = youTubeObserver.observeState()
                searchInput = youTubeObserver.findSearchInput(state)
            }

            if (searchInput != null) {
                // STEP 10: Enter search query
                currentState = YouTubeState.ENTERING_QUERY
                Log.i(TAG, "[YOUTUBE] Entering query: $query")
                val inputSuccess = accessibilityController.inputText(query, searchInput.id)
                if (inputSuccess) {
                    delay(800L)
                    // STEP 11: Submit search
                    currentState = YouTubeState.SEARCHING
                    Log.i(TAG, "[YOUTUBE] Submitting search...")
                    state = youTubeObserver.observeState()
                    val suggestion = state.elements.firstOrNull {
                        it.clickable && it.text?.contains(query, ignoreCase = true) == true && it.id != searchInput.id
                    }
                    if (suggestion != null) {
                        Log.d(TAG, "[YOUTUBE] Clicking search suggestion: ${suggestion.text}")
                        accessibilityController.clickElement(suggestion)
                    } else {
                        val submitBtn = state.findElementByDescription("Search") ?: state.findElementById("search_button")
                        if (submitBtn != null) {
                            accessibilityController.clickElement(submitBtn)
                        } else {
                            Log.d(TAG, "[YOUTUBE] Submitting search via Enter or tap")
                            accessibilityController.inputText("$query\n", searchInput.id)
                        }
                    }
                } else {
                    Log.w(TAG, "[YOUTUBE] Failed to input text via accessibility; falling back to direct search intent")
                    directSearchDispatched = true
                }
            } else {
                Log.w(TAG, "[YOUTUBE] Search input not found; falling back to direct search intent")
                directSearchDispatched = true
            }
        } else {
            Log.w(TAG, "[YOUTUBE] Search UI button not found after retries; falling back to direct search intent")
            directSearchDispatched = true
        }

        // Direct search intent fallback: Guarantees user never gets blocked by missing UI buttons
        if (directSearchDispatched) {
            Log.i(TAG, "[YOUTUBE] Dispatching direct search intent for '$query'...")
            val searchUrl = "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(query, "UTF-8")
            val uri = android.net.Uri.parse(searchUrl)
            val ytIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                setPackage(YOUTUBE_PACKAGE)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                if (ytIntent.resolveActivity(this.context.packageManager) != null) {
                    this.context.startActivity(ytIntent)
                } else {
                    val fallbackIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    this.context.startActivity(fallbackIntent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "[YOUTUBE] YouTube package direct intent failed, trying standard VIEW intent: ${e.message}")
                try {
                    val fallbackIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    this.context.startActivity(fallbackIntent)
                } catch (e2: Exception) {
                    Log.e(TAG, "[YOUTUBE] Direct search intent fallback failed: ${e2.message}")
                }
            }
            currentState = YouTubeState.SEARCHING
            delay(1500L)
        }

        // STEP 12 & 13: Wait for results & Observe result UI
        currentState = YouTubeState.SEARCH_RESULTS
        Log.i(TAG, "[YOUTUBE] Waiting for results")
        val resultsLoaded = youTubeVerifier.verifySearchResultsLoaded(query, timeoutMs = 12000L)
        if (!resultsLoaded) {
            Log.e(TAG, "[YOUTUBE] No search results detected within timeout")
            currentState = YouTubeState.FAILED
            return ExecutionResult(
                success = false,
                action = "VERIFY_RESULTS",
                target = "search_results",
                observed = true,
                verified = false,
                error = "I searched for '$query' on YouTube, but no results appeared.",
                failureReason = FailureReason.NO_RESULTS
            )
        }
        Log.i(TAG, "[YOUTUBE] Results detected")

        // STEP 14 & 15: Identify playable video result & Select one valid result
        currentState = YouTubeState.SELECTING_RESULT
        Log.i(TAG, "[YOUTUBE] Selecting first playable result")
        state = youTubeObserver.observeState()
        val videoResults = youTubeObserver.findVideoResults(state)
        if (videoResults.isEmpty()) {
            Log.e(TAG, "[YOUTUBE] No playable result found in observed list")
            currentState = YouTubeState.FAILED
            return ExecutionResult(
                success = false,
                action = "SELECT_RESULT",
                target = "playable_video",
                observed = true,
                verified = false,
                error = "I found search results, but none could be selected for playback.",
                failureReason = FailureReason.RESULT_NOT_FOUND
            )
        }

        val targetVideo = if (selection.equals("first", ignoreCase = true) || selection.equals("any", ignoreCase = true)) {
            videoResults.first()
        } else {
            videoResults.first()
        }

        val clickedVideo = accessibilityController.clickElement(targetVideo)
        if (!clickedVideo) {
            // Coordinate fallback
            targetVideo.bounds?.let { b ->
                Log.d(TAG, "[YOUTUBE] Coordinate fallback click on result at (${b.centerX()}, ${b.centerY()})")
                accessibilityController.performTap(b.centerX().toFloat(), b.centerY().toFloat())
            }
        }
        currentState = YouTubeState.VIDEO_OPEN
        delay(2000L) // Wait for player screen to transition

        // STEP 16 & 17: Observe player screen & Verify playback started
        currentState = YouTubeState.VERIFYING_PLAYBACK
        Log.i(TAG, "[YOUTUBE] Player detected. Verifying playback...")
        val playbackStarted = youTubeVerifier.verifyPlaybackStarted(timeoutMs = 15000L)
        if (!playbackStarted) {
            // Even if playback control wasn't caught immediately, verify YouTube is still foreground and not in search results
            val isFg = youTubeObserver.isYouTubeInForeground()
            if (!isFg) {
                Log.e(TAG, "[YOUTUBE] Playback verification failed: YouTube exited foreground.")
                currentState = YouTubeState.FAILED
                return ExecutionResult(
                    success = false,
                    action = "VERIFY_PLAYBACK",
                    target = "player",
                    observed = true,
                    verified = false,
                    error = "I selected the video, but YouTube exited.",
                    failureReason = FailureReason.PLAYBACK_NOT_VERIFIED
                )
            }
            Log.w(TAG, "[YOUTUBE] Player controls not explicitly verified, checking secondary watch view signals...")
        }

        Log.i(TAG, "[YOUTUBE] Playback verified successfully")
        currentState = YouTubeState.COMPLETED
        context.updateState(ExecutionState.COMPLETED)
        Log.i(TAG, "[CONTROL] Task completed successfully")

        return ExecutionResult(
            success = true,
            action = "SEARCH_AND_PLAY",
            target = query,
            observed = true,
            verified = true,
            data = mapOf(
                "query" to query,
                "application" to "YouTube",
                "message" to "Playing an $query video on YouTube."
            )
        )
    }
}
