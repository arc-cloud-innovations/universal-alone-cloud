package com.alone.agent.screen

import android.util.Log
import com.alone.actions.ActionResult

/**
 * Record of a screen transition within an application session.
 */
data class ScreenTransitionRecord(
    val timestamp: Long = System.currentTimeMillis(),
    val fromApp: String,
    val toApp: String,
    val fromScreen: String,
    val toScreen: String,
    val actionTriggered: String? = null
)

/**
 * Maintains live session memory for the active foreground application.
 * Retains session context (current app, screen, capabilities, action history)
 * and detects when the user switches applications to rebuild the live model.
 */
class ApplicationSessionMemory {

    companion object {
        private const val TAG = "AppSessionMemory"
        val instance by lazy { ApplicationSessionMemory() }
    }

    var currentApp: String = "System"
        private set
    var previousApp: String = ""
        private set

    var currentPackage: String = ""
        private set
    var previousPackage: String = ""
        private set

    var currentScreen: String = "Main"
        private set
    var previousScreen: String = ""
        private set

    var currentScreenRole: ScreenRole = ScreenRole.GENERIC
        private set

    var currentCapabilityMap: ApplicationCapabilityMap? = null
        private set

    var lastAction: String? = null
        private set
    var lastActionResult: ActionResult? = null
        private set

    var taskState: String? = null
        private set

    private val transitions = mutableListOf<ScreenTransitionRecord>()

    /**
     * Updates session memory when a new screen state and capability map are observed.
     * Detects app switches and screen transitions.
     */
    fun updateScreen(newState: LiveScreenState, capabilityMap: ApplicationCapabilityMap) {
        val newApp = newState.appName
        val newPkg = newState.packageName
        val newScreen = if (newState.screenTitle.isNotBlank()) newState.screenTitle else capabilityMap.screenRole.name

        val isAppSwitch = currentPackage.isNotBlank() && newPkg.isNotBlank() && currentPackage != newPkg
        val isScreenChange = currentScreen.isNotBlank() && newScreen.isNotBlank() && currentScreen != newScreen

        if (isAppSwitch) {
            Log.i(TAG, "Application switch detected: '$currentApp' ($currentPackage) -> '$newApp' ($newPkg). Rebuilding live screen model.")
            previousApp = currentApp
            previousPackage = currentPackage
            previousScreen = currentScreen

            transitions.add(
                ScreenTransitionRecord(
                    fromApp = previousApp,
                    toApp = newApp,
                    fromScreen = previousScreen,
                    toScreen = newScreen,
                    actionTriggered = lastAction
                )
            )

            // Reset old app-specific session task state
            taskState = null
        } else if (isScreenChange) {
            Log.i(TAG, "Screen transition detected in '$newApp': '$currentScreen' -> '$newScreen'")
            previousScreen = currentScreen
            transitions.add(
                ScreenTransitionRecord(
                    fromApp = currentApp,
                    toApp = newApp,
                    fromScreen = previousScreen,
                    toScreen = newScreen,
                    actionTriggered = lastAction
                )
            )
        }

        currentApp = newApp
        currentPackage = newPkg
        currentScreen = newScreen
        currentScreenRole = capabilityMap.screenRole
        currentCapabilityMap = capabilityMap
    }

    /**
     * Records the most recent UI action performed and its execution result.
     */
    fun recordAction(action: String, result: ActionResult) {
        lastAction = action
        lastActionResult = result
        Log.d(TAG, "Recorded action: $action, success=${result.success}")
    }

    /**
     * Sets current task state (e.g. "SEARCHING_FOR_VIDEO", "FORM_FILLING").
     */
    fun setTaskState(state: String?) {
        this.taskState = state
    }

    /**
     * Generates a context summary for ALONE Brain describing the live foreground state.
     */
    fun getLiveContextSummary(): String {
        val map = currentCapabilityMap ?: return "No foreground application state observed yet."
        val actions = map.actionControls.map { it.label }.take(4).joinToString(", ")
        val nav = map.navigationControls.map { it.label }.take(4).joinToString(", ")

        return buildString {
            append("Active Application: $currentApp ($currentPackage)\n")
            append("Screen: $currentScreen (Role: ${currentScreenRole.name})\n")
            if (previousApp.isNotBlank() && previousApp != currentApp) {
                append("Previous Application: $previousApp\n")
            }
            if (previousScreen.isNotBlank() && previousScreen != currentScreen) {
                append("Previous Screen: $previousScreen\n")
            }
            if (actions.isNotBlank()) append("Available Actions: $actions\n")
            if (nav.isNotBlank()) append("Navigation: $nav\n")
            if (lastAction != null) append("Last Action: $lastAction (Success: ${lastActionResult?.success})\n")
            if (taskState != null) append("Task State: $taskState\n")
        }.trim()
    }

    /**
     * Clears all session data (e.g. on task completion or explicit reset).
     */
    fun clear() {
        currentApp = "System"
        previousApp = ""
        currentPackage = ""
        previousPackage = ""
        currentScreen = "Main"
        previousScreen = ""
        currentScreenRole = ScreenRole.GENERIC
        currentCapabilityMap = null
        lastAction = null
        lastActionResult = null
        taskState = null
        transitions.clear()
    }
}
