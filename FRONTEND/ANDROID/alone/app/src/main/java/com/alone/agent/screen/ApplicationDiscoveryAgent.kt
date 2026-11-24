package com.alone.agent.screen

import android.content.Context
import android.util.Log
import com.alone.accessibility.AloneAccessibilityService
import com.alone.actions.ActionResult

/**
 * ALONE — Application Discovery & Control Agent.
 *
 * Implements the core live screen observation and autonomous control loop:
 * SEE -> IDENTIFY -> READ -> UNDERSTAND -> DISCOVER -> PLAN -> CONTROL -> OBSERVE -> VERIFY -> CONTINUE
 *
 * Dynamically understands whatever application the user currently has open
 * (e.g., YouTube, Chrome, Notes, Calendar, Gmail, Maps, Settings, etc.)
 * by constructing and maintaining a live semantic ApplicationCapabilityMap.
 */
class ApplicationDiscoveryAgent(private val context: Context) {

    companion object {
        private const val TAG = "AppDiscoveryAgent"
    }

    val observer = LiveScreenObserver(context)
    val actionEngine = LiveScreenActionEngine(context, observer)
    val sessionMemory = ApplicationSessionMemory.instance

    private fun sleep(ms: Long) {
        try { Thread.sleep(ms) } catch (e: Exception) {}
    }

    /**
     * Step 1 & 2: Observe live UI and discover application capabilities.
     * Updates ApplicationSessionMemory and returns a fresh ApplicationCapabilityMap.
     */
    fun discoverLiveApplication(forceRefresh: Boolean = true): ApplicationCapabilityMap {
        val screenState = observer.captureLiveScreen(forceRefresh = forceRefresh)
        val capabilityMap = screenState.toCapabilityMap()
        sessionMemory.updateScreen(screenState, capabilityMap)

        Log.i(TAG, "Discovered live application: ${capabilityMap.appName} (${capabilityMap.packageName}) on screen '${capabilityMap.screenTitle}' (Role: ${capabilityMap.screenRole}). Actionable controls: ${capabilityMap.allDiscoveredControls.size}")
        return capabilityMap
    }

    /**
     * Matches a natural language user command against discovered live capabilities and executes the appropriate control.
     * Example: "Click the search option", "Open library", "Tap settings".
     */
    fun matchAndExecuteCapability(query: String): ActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            AloneAccessibilityService.openAccessibilitySettings(context)
            return ActionResult(
                success = false,
                action = "APP_CONTROL",
                message = "Accessibility service is not active. I've opened Accessibility Settings for you — please turn on ALONE under Installed apps."
            )
        }

        // 1. Observe current screen and build capability map
        val beforeState = observer.captureLiveScreen(forceRefresh = true)
        val capabilityMap = beforeState.toCapabilityMap()
        sessionMemory.updateScreen(beforeState, capabilityMap)

        // 2. Find matching capability or control
        val matchedControl = capabilityMap.findControlForQuery(query)

        if (matchedControl == null) {
            // Fallback: try raw element search
            val rawMatch = beforeState.findBestMatch(query)
            if (rawMatch == null) {
                Log.w(TAG, "No capability or element matched '$query' on ${beforeState.appName} ${beforeState.screenTitle}")
                val failResult = ActionResult(
                    success = false,
                    action = "APP_CONTROL",
                    message = "I couldn't find \"$query\" on the current screen of ${beforeState.appName}."
                )
                sessionMemory.recordAction("MATCH_CONTROL: $query", failResult)
                return failResult
            }

            // Click the raw element
            val clickRes = actionEngine.clickTarget(rawMatch.semanticLabel)
            sessionMemory.recordAction("CLICK: ${rawMatch.semanticLabel}", clickRes)
            return clickRes
        }

        Log.i(TAG, "Matched query '$query' to capability: ${matchedControl.capability} on '${matchedControl.label}'")

        // 3. Execute appropriate action based on capability
        val result = when (matchedControl.capability) {
            SemanticAction.SEARCH -> {
                actionEngine.clickTarget(matchedControl.label)
            }
            SemanticAction.CREATE -> {
                actionEngine.clickTarget(matchedControl.label)
            }
            SemanticAction.OPEN_MEDIA -> {
                actionEngine.clickTarget(matchedControl.label)
            }
            SemanticAction.SELECT_TAB -> {
                actionEngine.clickTarget(matchedControl.label)
            }
            SemanticAction.OPEN_MENU -> {
                actionEngine.clickTarget(matchedControl.label)
            }
            SemanticAction.NAVIGATE_BACK -> {
                actionEngine.navigate("back")
            }
            SemanticAction.TOGGLE -> {
                actionEngine.toggleSwitch(matchedControl.label)
            }
            SemanticAction.SCROLL -> {
                actionEngine.scroll(forward = true)
            }
            SemanticAction.SUBMIT -> {
                actionEngine.submitSearch()
            }
            else -> {
                actionEngine.clickTarget(matchedControl.label)
            }
        }

        // 4. Observe resulting screen and update capability map
        sleep(500)
        val afterState = observer.captureLiveScreen(forceRefresh = true)
        val newMap = afterState.toCapabilityMap()
        sessionMemory.updateScreen(afterState, newMap)
        sessionMemory.recordAction("EXECUTE_CAPABILITY: ${matchedControl.capability}", result)

        return result
    }

    /**
     * Executes the in-app search workflow:
     * Focus search field -> Type query -> Submit search -> Observe and verify results.
     */
    fun executeInAppSearch(query: String, submit: Boolean = true): ActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            AloneAccessibilityService.openAccessibilitySettings(context)
            return ActionResult(
                success = false,
                action = "APP_SEARCH",
                message = "Accessibility service is not active. I've opened Accessibility Settings for you."
            )
        }

        Log.i(TAG, "Executing in-app search for: \"$query\"")

        // 1. Observe current screen
        var state = observer.captureLiveScreen(forceRefresh = true)
        var capMap = state.toCapabilityMap()
        sessionMemory.updateScreen(state, capMap)

        // If not already on search screen and search input is not visible, tap Search
        val hasSearchInput = state.editableElements.any { it.matchesQuery("search") }
        if (!hasSearchInput) {
            val searchControl = capMap.findControlForCapability(SemanticAction.SEARCH)
            if (searchControl != null) {
                Log.i(TAG, "Activating search control '${searchControl.label}' first...")
                actionEngine.clickTarget(searchControl.label)
                sleep(600)
                state = observer.captureLiveScreen(forceRefresh = true)
                capMap = state.toCapabilityMap()
                sessionMemory.updateScreen(state, capMap)
            }
        }

        // 2. Find search input field and enter text
        val typeResult = actionEngine.typeText(query, "search")
        if (!typeResult.success) {
            Log.w(TAG, "Failed to enter search query into field.")
            sessionMemory.recordAction("SEARCH_TYPE", typeResult)
            return typeResult
        }

        sleep(400)

        // 3. Submit search
        if (submit) {
            val submitResult = actionEngine.submitSearch()
            sleep(800)

            // 4. Observe results screen and verify
            val resultsState = observer.captureLiveScreen(forceRefresh = true)
            val resultsMap = resultsState.toCapabilityMap()
            sessionMemory.updateScreen(resultsState, resultsMap)

            val hasResults = resultsState.mediaCards.isNotEmpty() ||
                    resultsState.visibleTexts.any { it.contains(query, ignoreCase = true) } ||
                    resultsState.elements.size > 5

            val finalMessage = if (hasResults) {
                "Searched ${state.appName} for \"$query\" and found results."
            } else {
                "Entered \"$query\" in ${state.appName} search."
            }

            val finalResult = ActionResult(
                success = submitResult.success,
                action = "APP_SEARCH",
                message = finalMessage
            )
            sessionMemory.recordAction("APP_SEARCH: $query", finalResult)
            return finalResult
        } else {
            return typeResult
        }
    }

    /**
     * Generates a conversational report of what can be done on the current live screen.
     */
    fun reportScreenCapabilities(): String {
        val map = discoverLiveApplication(forceRefresh = true)
        return map.toVisualTreeString() + "\n\n" + map.summarizeForVoice()
    }
}
