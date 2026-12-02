package com.alone.brain.response

import com.alone.actions.ActionResult
import com.alone.agent.screen.ApplicationSessionMemory
import com.alone.agent.screen.ScreenRole
import com.alone.brain.StructuredIntent

/**
 * Execution context provided to NaturalResponseEngine to craft context-aware responses.
 */
data class ResponseContext(
    val userRequest: String = "",
    val intent: StructuredIntent = StructuredIntent(),
    val result: ActionResult = ActionResult(true, "", ""),
    val verified: Boolean = true,
    val currentApp: String = "System",
    val currentScreen: String = "Home",
    val screenRole: ScreenRole = ScreenRole.GENERIC,
    val activeQuery: String? = null,
    val isMultiStep: Boolean = false,
    val errorMessage: String? = null
)

/**
 * ALONE Natural Conversation & Response Engine.
 *
 * Transforms technical tool results, accessibility actions, and task execution states
 * into natural, concise, human-like voice responses inspired by JARVIS/ULTRON.
 *
 * Guiding principles:
 * 1. Calm, intelligent, respectful, and concise.
 * 2. Never exposes internal tool names, coordinates, node IDs, JSON, or debug logs.
 * 3. Never claims an action succeeded unless verified.
 * 4. Context-aware: understands follow-ups ("open the first one", "turn it off").
 * 5. Uses fast deterministic templates for simple commands and contextual reasoning for apps.
 */
object NaturalResponseEngine {

    /**
     * Generates a conversational response tailored for speech and UI display.
     */
    fun generateResponse(context: ResponseContext): String {
        val intentName = context.intent.intent.uppercase()
        val target = context.intent.target ?: ""
        val params = context.intent.parameters
        val result = context.result
        val verified = context.verified
        val app = if (context.currentApp.isNotBlank() && context.currentApp != "System") context.currentApp else "the app"

        // 1. Failure & Permission Explanations (Never claim success)
        if (!result.success || !verified) {
            return formatFailureResponse(context)
        }

        // 2. Intent-Specific Natural Responses
        return when (intentName) {
            // --- Application Launch & Navigation ---
            "OPEN_APPLICATION" -> {
                val appName = target.ifBlank { "the application" }
                "Opening $appName."
            }

            "CLOSE_APPLICATION" -> {
                val appName = target.ifBlank { "the application" }
                "Closed $appName."
            }

            "SYSTEM_NAV" -> {
                when (target.uppercase()) {
                    "BACK" -> "Going back."
                    "HOME" -> "Done."
                    "RECENTS" -> "Opening recent apps."
                    "NOTIFICATIONS" -> "Opening notifications."
                    else -> "Done."
                }
            }

            "SCROLL_SCREEN" -> {
                val dir = if (target.uppercase() == "UP") "up" else "down"
                "Scrolled $dir."
            }

            // --- Device Controls (Wi-Fi, Bluetooth, Torch, Volume, etc.) ---
            "DEVICE_CONTROL" -> {
                formatDeviceControlResponse(context)
            }

            "FLASHLIGHT_CONTROL" -> {
                val on = target.uppercase() == "ON"
                if (on) "Flashlight is on." else "Flashlight is off."
            }

            "BATTERY_INFO" -> {
                cleanSystemMetrics(result.message, "Battery")
            }

            "TIME_INFO" -> {
                cleanSystemMetrics(result.message, "Time")
            }

            "SYSTEM_INFO", "DEVICE_INFO" -> {
                cleanSystemMetrics(result.message, "Device")
            }

            "STORAGE_INFO" -> {
                cleanSystemMetrics(result.message, "Storage")
            }

            "RAM_INFO" -> {
                cleanSystemMetrics(result.message, "RAM")
            }

            "LIST_APPLICATIONS" -> {
                cleanSystemMetrics(result.message, "Applications")
            }

            // --- Application Discovery & In-App Search ---
            "APP_SEARCH", "SEARCH" -> {
                val query = context.activeQuery ?: target.ifBlank { "your request" }
                if (app.isNotBlank() && app != "the app") {
                    "Done. I searched $app for $query."
                } else {
                    "Done. Searched for $query."
                }
            }

            "APP_CONTROL", "SCREEN_CONTROL" -> {
                formatScreenControlResponse(context)
            }

            "SCREEN_CAPABILITIES" -> {
                formatScreenCapabilities(context)
            }

            "SCREEN_READ", "SCREEN_QUERY" -> {
                formatScreenQueryResponse(context)
            }

            "SEARCH_WEB" -> {
                val q = target.ifBlank { "the web" }
                "Searching Google for $q."
            }

            "ASSISTANT_INFO" -> {
                "I am ALONE, your system-level personal AI assistant. Ready when you are."
            }

            "TASK_CANCEL" -> {
                "Stopped."
            }

            "TASK_PAUSE" -> {
                "Paused."
            }

            "TASK_RESUME" -> {
                "Resuming."
            }

            // --- Context-Aware Assistant Capabilities ---
            "SEARCH_FILES", "SEARCH_CONTACTS", "SEARCH_CALENDAR", "CREATE_CALENDAR_EVENT",
            "ANALYZE_SCREEN", "CONFIRM_ACTION", "CANCEL_ACTION", "OPEN_RESULT_ITEM", "CALL_CONTACT" -> {
                if (result.message.isNotBlank()) {
                    sanitizeRawMessage(result.message)
                } else {
                    "Done."
                }
            }

            else -> {
                // Sanitize raw message to remove technical tokens
                sanitizeRawMessage(result.message)
            }
        }
    }

    /**
     * Formats natural responses for device settings (Wi-Fi, Bluetooth, Volume, etc.).
     */
    private fun formatDeviceControlResponse(context: ResponseContext): String {
        val tool = context.intent.target?.lowercase() ?: ""
        val action = (context.intent.parameters["action"] as? String)?.uppercase() ?: ""
        val level = context.intent.parameters["level"]

        return when {
            tool.contains("wifi") -> {
                if (action == "TURN_ON") "Done. Wi-Fi is on."
                else if (action == "TURN_OFF") "Done. Wi-Fi is off."
                else "Wi-Fi settings opened."
            }
            tool.contains("bluetooth") -> {
                if (action == "TURN_ON") "Done. Bluetooth is on."
                else if (action == "TURN_OFF") "Done. Bluetooth is off."
                else "Bluetooth settings opened."
            }
            tool.contains("flashlight") -> {
                if (action == "TURN_ON") "Flashlight is on."
                else "Flashlight is off."
            }
            tool.contains("volume") -> {
                "Done."
            }
            tool.contains("brightness") -> {
                if (level != null) "Brightness set to ${(level as Number).toFloat() * 100}%." else "Brightness adjusted."
            }
            tool.contains("donotdisturb") || tool.contains("dnd") -> {
                if (action == "TURN_ON") "Do Not Disturb is on." else "Do Not Disturb is off."
            }
            tool.contains("rotation") -> {
                if (action == "TURN_ON") "Auto-rotate is on." else "Auto-rotate is off."
            }
            tool.contains("screenshot") -> {
                "Screenshot taken."
            }
            else -> {
                "Done."
            }
        }
    }

    /**
     * Formats natural responses for in-screen UI control actions (Click, Select, Type).
     */
    private fun formatScreenControlResponse(context: ResponseContext): String {
        val action = (context.intent.parameters["action"] as? String)?.uppercase() ?: "CLICK"
        val target = context.intent.target ?: ""
        val ordinal = context.intent.parameters["ordinal"] as? Int

        return when (action) {
            "CLICK", "TAP" -> {
                when {
                    ordinal != null -> "Opening it."
                    target.contains("first", ignoreCase = true) || target.contains("video", ignoreCase = true) -> "Opening it."
                    target.contains("search", ignoreCase = true) -> "I found it."
                    target.isNotBlank() -> "Tapped $target."
                    else -> "Done."
                }
            }
            "SEARCH" -> {
                val q = context.activeQuery ?: target
                "Searching for $q."
            }
            "SUBMIT_SEARCH" -> {
                "Searching now."
            }
            "TYPE" -> {
                val txt = (context.intent.parameters["text"] as? String) ?: target
                "Entered \"$txt\"."
            }
            "TOGGLE" -> {
                val state = context.intent.parameters["state"] as? String
                if (state != null) "Turned $state." else "Toggled."
            }
            "CLEAR_TEXT" -> {
                "Cleared."
            }
            else -> "Done."
        }
    }

    /**
     * Formats screen observation responses (e.g. "What is this?").
     */
    private fun formatScreenQueryResponse(context: ResponseContext): String {
        val app = context.currentApp
        val screen = context.currentScreen
        val role = context.screenRole

        // If explaining the screen
        if (context.intent.parameters["action"] == "EXPLAIN_SCREEN" || context.userRequest.contains("what is this", ignoreCase = true)) {
            return when {
                app.equals("YouTube", ignoreCase = true) && role == ScreenRole.SEARCH_RESULTS ->
                    "You're looking at YouTube search results."
                app.equals("YouTube", ignoreCase = true) && role == ScreenRole.MEDIA_VIEW ->
                    "You're watching a video on YouTube."
                app.equals("YouTube", ignoreCase = true) ->
                    "This is YouTube's $screen screen."
                app.isNotBlank() && app != "System" ->
                    "You're on the $screen page in $app."
                else ->
                    "You're on the home screen."
            }
        }

        return sanitizeRawMessage(context.result.message)
    }

    /**
     * Formats what can be done on the current screen (concise and non-robotic).
     */
    private fun formatScreenCapabilities(context: ResponseContext): String {
        val app = context.currentApp
        val role = context.screenRole

        return when {
            app.equals("YouTube", ignoreCase = true) && role == ScreenRole.HOME ->
                "You can search, browse recommendations, watch shorts, or explore your library."
            app.equals("YouTube", ignoreCase = true) && role == ScreenRole.SEARCH_RESULTS ->
                "You can open any of the visible videos, refine your search query, or scroll down for more results."
            app.equals("Settings", ignoreCase = true) ->
                "You can search for settings, configure connections, adjust display, or scroll through options."
            else -> {
                val raw = context.result.message
                if (raw.contains("Here's what you can do:", ignoreCase = true)) {
                    val lines = raw.lines().filter { it.startsWith("• ") }.take(4).map { it.removePrefix("• ").trim() }
                    if (lines.isNotEmpty()) {
                        "You can ${lines.joinToString(", ") { it.lowercase() }}."
                    } else "You can search or interact with visible controls on this screen."
                } else "You can interact with the controls currently visible on this screen."
            }
        }
    }

    /**
     * Formats graceful failure explanations without fabricating certainty or leaking internals.
     */
    private fun formatFailureResponse(context: ResponseContext): String {
        val msg = context.result.message.lowercase()
        val app = context.currentApp

        return when {
            msg.contains("accessibility service is not active") || msg.contains("accessibility") ->
                "I need permission to control this part of the device. I've opened Accessibility Settings for you."
            msg.contains("couldn't find") || msg.contains("could not find") -> {
                val target = context.intent.target ?: "that control"
                "I couldn't find \"$target\" on the current screen."
            }
            msg.contains("permission") || msg.contains("restricted") ->
                "Android doesn't allow me to perform that action without permission."
            msg.contains("cannot scroll") ->
                "The screen cannot scroll any further."
            else ->
                "I couldn't complete that action. Please check the current screen."
        }
    }

    /**
     * Sanitizes raw execution messages to remove all technical logs and IDs.
     */
    private fun sanitizeRawMessage(raw: String): String {
        if (raw.isBlank()) return "Done."

        var clean = raw
            .replace(Regex("com\\.[a-zA-Z0-9_.]+:id/[a-zA-Z0-9_]+"), "")
            .replace(Regex("AccessibilityNodeInfo\\[.*?\\]"), "")
            .replace(Regex("action execution successful\\.?", RegexOption.IGNORE_CASE), "Done.")
            .replace(Regex("tool execution completed successfully\\.?", RegexOption.IGNORE_CASE), "Done.")
            .replace(Regex("click operation completed\\.?", RegexOption.IGNORE_CASE), "Done.")
            .trim()

        if (clean.isBlank()) return "Done."
        return clean
    }

    private fun cleanSystemMetrics(raw: String, label: String): String {
        return raw.trim().ifBlank { "$label information retrieved." }
    }
}
