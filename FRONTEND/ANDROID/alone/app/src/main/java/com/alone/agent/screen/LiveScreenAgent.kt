package com.alone.agent.screen

import android.content.Context
import android.util.Log
import com.alone.actions.ActionResult

/**
 * Dedicated Live Screen Understanding & Application Control Agent for ALONE.
 * Observes the active screen, discovers available application capabilities,
 * matches user goals semantically, executes UI controls, and verifies results.
 */
class LiveScreenAgent(private val context: Context) {

    companion object {
        private const val TAG = "LiveScreenAgent"
    }

    val observer = LiveScreenObserver(context)
    val actionEngine = LiveScreenActionEngine(context, observer)
    val appDiscoveryAgent = ApplicationDiscoveryAgent(context)

    /**
     * Answers: "Hey ALONE, what can I do here?" or "What can I do on this screen?"
     */
    fun whatCanIDoHere(): String {
        if (com.alone.accessibility.AloneAccessibilityService.instance == null) {
            com.alone.accessibility.AloneAccessibilityService.openAccessibilitySettings(context)
            return "Accessibility service is not active. I've opened Accessibility Settings for you — please find ALONE under Installed apps or services and turn it on."
        }
        val capMap = appDiscoveryAgent.discoverLiveApplication(forceRefresh = true)
        val report = CapabilityDiscoveryEngine.buildCapabilityReport(observer.captureLiveScreen(forceRefresh = false))
        Log.i(TAG, "whatCanIDoHere() for app ${capMap.appName}:\n${capMap.toVisualTreeString()}")
        return report
    }

    /**
     * Answers: "Hey ALONE, read this screen" or "What is on my screen?"
     */
    fun readScreen(): String {
        if (com.alone.accessibility.AloneAccessibilityService.instance == null) {
            com.alone.accessibility.AloneAccessibilityService.openAccessibilitySettings(context)
            return "Accessibility service is not active. I've opened Accessibility Settings for you — please find ALONE under Installed apps or services and turn it on."
        }
        val state = observer.captureLiveScreen(forceRefresh = true)
        val summary = state.summarizeContent()
        Log.i(TAG, "readScreen() for app ${state.appName}: $summary")
        return summary
    }

    /**
     * Executes interactive screen control based on natural-language action commands.
     */
    fun executeScreenAction(
        action: String,
        target: String? = null,
        parameters: Map<String, Any> = emptyMap()
    ): ActionResult {
        Log.i(TAG, "executeScreenAction: action=$action, target=$target, params=$parameters")

        return when (action.uppercase()) {
            "CAPABILITIES", "WHAT_CAN_I_DO", "DISCOVER" -> {
                ActionResult(
                    success = true,
                    action = "SCREEN_CAPABILITIES",
                    message = whatCanIDoHere()
                )
            }

            "READ_SCREEN", "SUMMARIZE" -> {
                ActionResult(
                    success = true,
                    action = "SCREEN_READ",
                    message = readScreen()
                )
            }

            "SEARCH", "IN_APP_SEARCH" -> {
                val query = target ?: (parameters["query"] as? String) ?: (parameters["text"] as? String) ?: ""
                val submit = (parameters["submit"] as? Boolean) ?: true
                if (query.isBlank()) {
                    ActionResult(false, "SEARCH", "Please specify what you'd like to search for.")
                } else {
                    appDiscoveryAgent.executeInAppSearch(query, submit)
                }
            }

            "SUBMIT_SEARCH", "SUBMIT" -> {
                actionEngine.submitSearch()
            }

            "CLICK", "TAP", "OPEN" -> {
                val elemTarget = target ?: (parameters["target"] as? String) ?: ""
                if (elemTarget.isBlank()) {
                    ActionResult(false, "CLICK", "Please specify which button or item you'd like me to tap.")
                } else {
                    // Try semantic capability match first through ApplicationDiscoveryAgent
                    appDiscoveryAgent.matchAndExecuteCapability(elemTarget)
                }
            }

            "TOGGLE" -> {
                val switchTarget = target ?: (parameters["target"] as? String) ?: ""
                val desiredState = when (val s = parameters["state"]) {
                    is Boolean -> s
                    is String -> when (s.uppercase()) {
                        "ON", "TRUE", "ENABLE" -> true
                        "OFF", "FALSE", "DISABLE" -> false
                        else -> null
                    }
                    else -> null
                }
                if (switchTarget.isBlank()) {
                    ActionResult(false, "TOGGLE", "Please specify which switch you'd like me to toggle.")
                } else {
                    actionEngine.toggleSwitch(switchTarget, desiredState)
                }
            }

            "TYPE", "ENTER_TEXT" -> {
                val textToType = (parameters["text"] as? String) ?: target ?: ""
                val field = (parameters["field"] as? String) ?: if (parameters["text"] != null) target else null
                if (textToType.isBlank()) {
                    ActionResult(false, "TYPE", "Please specify what text you'd like me to enter.")
                } else {
                    actionEngine.typeText(textToType, field)
                }
            }

            "CLEAR_TEXT" -> {
                val field = target ?: (parameters["field"] as? String)
                actionEngine.clearText(field)
            }

            "SCROLL_DOWN", "SCROLL_FORWARD" -> {
                actionEngine.scroll(forward = true)
            }

            "SCROLL_UP", "SCROLL_BACKWARD" -> {
                actionEngine.scroll(forward = false)
            }

            "NAVIGATE_BACK", "BACK" -> {
                actionEngine.navigate("back")
            }

            "NAVIGATE_HOME", "HOME" -> {
                actionEngine.navigate("home")
            }

            "OPEN_RECENTS", "RECENTS" -> {
                actionEngine.navigate("recents")
            }

            "OPEN_NOTIFICATIONS" -> {
                actionEngine.navigate("notifications")
            }

            else -> {
                // Try intelligent fallback: if target exists, attempt to find and click it
                if (!target.isNullOrBlank()) {
                    appDiscoveryAgent.matchAndExecuteCapability(target)
                } else {
                    ActionResult(false, action, "I didn't understand the requested screen action.")
                }
            }
        }
    }
}
