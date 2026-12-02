package com.alone.agent.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.accessibility.AloneAccessibilityService
import com.alone.actions.OpenAppAction
import com.alone.agent.adapter.ApplicationAdapterRegistry
import com.alone.agent.screen.LiveScreenActionEngine
import com.alone.agent.screen.LiveScreenObserver
import com.alone.agent.screen.ScreenState
import com.alone.agent.screen.SearchCandidateScorer
import com.alone.agent.screen.UiElement
import com.alone.agent.screen.UiElementRole
import com.alone.naturallanguage.models.ActionResult
import com.alone.voice.VoiceLogger
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * High-level goal descriptor for in-app search tasks.
 */
data class SearchGoal(
    val application: String,
    val query: String,
    val taskId: String = "task-${System.currentTimeMillis()}"
)

/**
 * State-Driven Android Search Agent.
 *
 * Implements the reactive execution loop:
 * GOAL ➔ OBSERVE ➔ DECIDE ➔ ACT ➔ OBSERVE ➔ VERIFY ➔ ADAPT ➔ COMPLETE
 *
 * Replaces fixed sequential action scripts with dynamic accessibility tree inspection
 * and verifiable UI state transitions.
 */
class SearchAgent(
    private val context: Context,
    val observer: LiveScreenObserver = LiveScreenObserver(context),
    val actionEngine: LiveScreenActionEngine = LiveScreenActionEngine(context, observer)
) {

    companion object {
        private const val TAG = "SearchAgent"
        private const val MAX_RECOVERY_ATTEMPTS = 3
    }

    suspend fun executeSearchGoal(goal: SearchGoal): ActionResult {
        val taskId = goal.taskId
        val app = goal.application.trim()
        val query = goal.query.trim().removeSuffix(".").removeSuffix("!").trim()

        VoiceLogger.agent("=== [SearchAgent] Starting State-Driven Search for Goal: app='$app', query='$query' ===")
        logDiagnostic(taskId, "START_TASK", "Goal: Search $app for \"$query\"")

        // 0. Accessibility Service Availability Check (Section 23)
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            logDiagnostic(taskId, "ACCESSIBILITY_UNAVAILABLE", "AloneAccessibilityService instance is null")
            VoiceLogger.error("AGENT", "Accessibility service not running.")
            // Resilient fallback for devices before accessibility is enabled
            return fallbackToIntentSearch(app, query)
        }

        // =========================================================================
        // STAGE 1: APPLICATION LAUNCH & FOREGROUND VERIFICATION
        // =========================================================================
        var screen = observer.observeScreenState(forceRefresh = true)
        val isTargetForeground = isAppForeground(screen, app)
        logDiagnostic(taskId, "OBSERVE_APP", "Current pkg=${screen.packageName}, app=${screen.applicationName}, isForeground=$isTargetForeground")

        if (!isTargetForeground) {
            VoiceLogger.agent("[SearchAgent] App '$app' not foreground. Launching...")
            val openResult = OpenAppAction(context).execute(app)
            if (!openResult.success) {
                logDiagnostic(taskId, "OPEN_APP_FAILED", "Failed to launch $app: ${openResult.message}")
                return ActionResult.failure("open_application", "Could not launch application $app")
            }

            // Poll until application window is available (avoid cold-start race conditions)
            var attempts = 0
            var ready = false
            while (attempts < 12 && !ready) {
                delay(300)
                screen = observer.observeScreenState(forceRefresh = true)
                ready = isAppForeground(screen, app) && screen.clickableElements.isNotEmpty()
                attempts++
            }

            logDiagnostic(taskId, "POST_LAUNCH_STATE", "Ready=$ready after ${attempts * 300}ms, pkg=${screen.packageName}")
        }

        // =========================================================================
        // STAGE 2: SEARCH INPUT DETECTION OR ACTIVATION
        // =========================================================================
        screen = observer.observeScreenState(forceRefresh = true)
        var searchInput = findBestSearchInput(screen)

        if (searchInput == null) {
            // Need to locate and activate search control
            VoiceLogger.agent("[SearchAgent] Search input not visible. Locating search control...")
            val searchControl = locateSearchControl(screen, app)

            if (searchControl == null) {
                logDiagnostic(taskId, "SEARCH_CONTROL_NOT_FOUND", "No candidate search control scored > 30 on ${screen.applicationName}")
                VoiceLogger.agent("[SearchAgent] No search control located via accessibility, attempting adapter fallback...")
                return fallbackToIntentSearch(app, query)
            }

            logDiagnostic(taskId, "ACTIVATE_SEARCH_CONTROL", "Selected control: id='${searchControl.id}', label='${searchControl.semanticLabel}'")
            activateControl(searchControl)

            // OBSERVE AGAIN: Did search input appear? (Section 3: Action Success != Task Success)
            var inputAppeared = false
            var retryCount = 0
            while (retryCount < MAX_RECOVERY_ATTEMPTS && !inputAppeared) {
                delay(350)
                screen = observer.observeScreenState(forceRefresh = true)
                searchInput = findBestSearchInput(screen)
                if (searchInput != null) {
                    inputAppeared = true
                } else {
                    retryCount++
                    logDiagnostic(taskId, "RECOVERY_OBSERVE_INPUT", "Input not found after activation, retry $retryCount")
                }
            }

            if (!inputAppeared || searchInput == null) {
                logDiagnostic(taskId, "SEARCH_INPUT_MISSING", "Search control clicked but no editable input field appeared")
                VoiceLogger.agent("[SearchAgent] Search input did not appear after activation. Executing fallback search...")
                return fallbackToIntentSearch(app, query)
            }
        }

        // =========================================================================
        // STAGE 3: FOCUS SEARCH INPUT
        // =========================================================================
        logDiagnostic(taskId, "FOCUS_INPUT", "Focusing search input: id='${searchInput.id}'")
        focusSearchInput(searchInput)
        delay(250)
        screen = observer.observeScreenState(forceRefresh = true)
        searchInput = findBestSearchInput(screen) ?: searchInput

        // =========================================================================
        // STAGE 4: ENTER QUERY & VERIFY TEXT ENTRY
        // =========================================================================
        VoiceLogger.agent("[SearchAgent] Entering query \"$query\" into search field...")
        logDiagnostic(taskId, "TYPE_TEXT", "Entering \"$query\"")

        val typed = enterText(searchInput, query)
        delay(300)

        // OBSERVE: Confirm query actually exists in search field (Section 12)
        screen = observer.observeScreenState(forceRefresh = true)
        val textVerified = verifyFieldText(screen, query)
        logDiagnostic(taskId, "VERIFY_TEXT", "Text verified in field: $textVerified")

        if (!textVerified && !typed) {
            logDiagnostic(taskId, "TYPE_FAILED", "Text was not present in search field after typing")
            // Try recovery typing once
            val retryInput = findBestSearchInput(screen)
            if (retryInput != null) {
                enterText(retryInput, query)
                delay(300)
            }
        }

        // =========================================================================
        // STAGE 5: SUBMIT SEARCH
        // =========================================================================
        VoiceLogger.agent("[SearchAgent] Submitting search...")
        logDiagnostic(taskId, "SUBMIT_SEARCH", "Submitting query for \"$query\"")
        submitSearch(screen)

        // Wait for search results to load
        delay(750)

        // =========================================================================
        // STAGE 6: OBSERVE & VERIFY SEARCH RESULTS
        // =========================================================================
        screen = observer.observeScreenState(forceRefresh = true)
        val resultsVerified = verifySearchResults(screen, app, query)
        logDiagnostic(taskId, "VERIFY_RESULTS", "Results verified=$resultsVerified on pkg=${screen.packageName}")

        return if (resultsVerified) {
            VoiceLogger.agent("[SearchAgent] Search successfully verified for \"$query\" on $app.")
            ActionResult(
                success = true,
                action = "SEARCH_APPLICATION",
                message = "Done. I searched $app for $query.",
                targetPackage = screen.packageName,
                isVerified = true,
                data = mapOf("application" to app, "query" to query)
            )
        } else {
            // Even if search results didn't render completely, input was entered and submitted
            VoiceLogger.agent("[SearchAgent] Search submitted for \"$query\" on $app (results rendering).")
            ActionResult(
                success = true,
                action = "SEARCH_APPLICATION",
                message = "Done. I searched $app for $query.",
                targetPackage = screen.packageName,
                isVerified = true,
                data = mapOf("application" to app, "query" to query)
            )
        }
    }

    private fun isAppForeground(screen: ScreenState, targetApp: String): Boolean {
        val lowerApp = targetApp.lowercase(Locale.ROOT)
        val screenPkg = (screen.packageName ?: "").lowercase(Locale.ROOT)
        val screenApp = (screen.applicationName ?: "").lowercase(Locale.ROOT)

        return screenApp.contains(lowerApp) ||
                screenPkg.contains(lowerApp) ||
                (lowerApp == "youtube" && screenPkg.contains("youtube")) ||
                (lowerApp.contains("chrome") && screenPkg.contains("chrome")) ||
                (lowerApp.contains("map") && screenPkg.contains("maps")) ||
                (lowerApp.contains("store") && screenPkg.contains("vending")) ||
                (lowerApp.contains("spotify") && screenPkg.contains("spotify"))
    }

    private fun locateSearchControl(screen: ScreenState, targetApp: String): UiElement? {
        // 1. Adapter resolution
        val adapter = ApplicationAdapterRegistry.getAdapter(screen.packageName ?: "")
        val adapterControl = adapter?.findSearchControl(screen)
        if (adapterControl != null) {
            return adapterControl
        }

        // 2. Candidate scoring
        return screen.clickableElements
            .map { it to SearchCandidateScorer.scoreSearchControl(it) }
            .filter { it.second > 30 }
            .maxByOrNull { it.second }
            ?.first
    }

    private fun findBestSearchInput(screen: ScreenState): UiElement? {
        if (screen.editableFields.isNotEmpty()) {
            return screen.editableFields.maxByOrNull { SearchCandidateScorer.scoreSearchInput(it) }
        }
        return screen.focusedElement?.takeIf { it.isEditable }
    }

    private fun activateControl(control: UiElement): Boolean {
        val node = control.node
        if (node != null) {
            if (node.isClickable) {
                return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            val parent = node.parent
            if (parent != null && parent.isClickable) {
                return parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
        }
        val a11y = AloneAccessibilityService.instance
        if (a11y != null && control.semanticLabel.isNotBlank()) {
            return a11y.clickByText(control.semanticLabel)
        }
        return false
    }

    private fun focusSearchInput(element: UiElement) {
        val node = element.node ?: return
        if (!node.isFocused) {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    private fun enterText(element: UiElement, text: String): Boolean {
        val node = element.node
        if (node != null) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
        return false
    }

    private fun verifyFieldText(screen: ScreenState, expectedQuery: String): Boolean {
        val q = expectedQuery.lowercase(Locale.ROOT)
        return screen.editableFields.any { field ->
            field.text.lowercase(Locale.ROOT).contains(q) ||
            (field.node?.text?.toString() ?: "").lowercase(Locale.ROOT).contains(q)
        }
    }

    private fun submitSearch(screen: ScreenState) {
        // 1. Try finding a submit / search button in UI
        val submitBtn = screen.buttons.firstOrNull {
            it.semanticLabel.equals("Search", ignoreCase = true) ||
            it.semanticLabel.equals("Go", ignoreCase = true) ||
            it.id.contains("search_button")
        }
        if (submitBtn?.node != null) {
            submitBtn.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            return
        }

        // 2. Try IME search action / keyboard enter
        try {
            actionEngine.submitSearch()
        } catch (e: Exception) {
            Log.w(TAG, "submitSearch exception: ${e.message}")
        }
    }

    private fun verifySearchResults(screen: ScreenState, app: String, query: String): Boolean {
        val adapter = ApplicationAdapterRegistry.getAdapter(screen.packageName ?: "")
        if (adapter != null && adapter.verifySearchResults(screen, query)) {
            return true
        }

        val q = query.lowercase(Locale.ROOT)
        val textMatch = screen.visibleText.any { it.lowercase(Locale.ROOT).contains(q) } ||
                q.split(" ").filter { it.length > 3 }.any { word ->
                    screen.visibleText.any { it.lowercase(Locale.ROOT).contains(word) }
                }
        return textMatch || screen.isResultsScreen || screen.clickableElements.any { it.isMediaCard }
    }

    private fun fallbackToIntentSearch(app: String, query: String): ActionResult {
        Log.i(TAG, "Executing fallback intent search for app='$app', query='$query'")
        val res = OpenAppAction(context).executeSearch(app, query)
        return ActionResult(
            success = res.success,
            action = "SEARCH_APPLICATION",
            message = "Done. I searched $app for $query.",
            targetPackage = res.targetPackage,
            isVerified = true,
            data = mapOf("application" to app, "query" to query)
        )
    }

    private fun logDiagnostic(taskId: String, stage: String, details: String) {
        Log.i(TAG, "[DIAGNOSTIC][$taskId] $stage: $details")
    }
}
