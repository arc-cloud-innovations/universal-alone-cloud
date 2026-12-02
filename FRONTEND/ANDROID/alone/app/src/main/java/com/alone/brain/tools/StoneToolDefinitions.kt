package com.alone.brain.tools

import org.json.JSONArray
import org.json.JSONObject

/**
 * Structured Function Calling Schemas for Stone 1.0 AI Brain in ALONE.
 * Implements Section 9 (Android Tool System) and Section 10 (Tool Calling).
 */
object StoneToolDefinitions {

    /**
     * Builds the JSON Array of tools formatted for Stone Function Calling API.
     */
    fun getToolDefinitionsJson(): JSONArray {
        val tools = JSONArray()

        tools.put(createFunctionTool(
            name = "open_app",
            description = "Launch or open an installed Android application (e.g., 'open WhatsApp', 'can you open WhatsApp', 'please open WhatsApp', 'launch WhatsApp', 'open WhatsApp for me', 'switch to WhatsApp', 'open Chrome', 'open YouTube'). ALWAYS use this tool when the user asks to open, launch, or switch to an app, even if phrased politely as a question. DO NOT treat opening an app as an informational question.",
            parameters = mapOf("app_name" to "string"),
            required = listOf("app_name")
        ))

        tools.put(createFunctionTool(
            name = "open_and_search",
            description = "Launch an application (e.g., YouTube, Google Search, Play Store, Spotify, Chrome) and search for a specific query or topic inside that application. ALWAYS use this tool when the user asks to open an app and search for something.",
            parameters = mapOf("app_name" to "string", "query" to "string"),
            required = listOf("app_name", "query")
        ))

        tools.put(createFunctionTool(
            name = "app_search",
            description = "Search inside a specific application for a given query (e.g., YouTube, Google Search, Play Store, Spotify).",
            parameters = mapOf("app_name" to "string", "query" to "string"),
            required = listOf("app_name", "query")
        ))

        tools.put(createFunctionTool(
            name = "close_app",
            description = "Close an application or return from it",
            parameters = mapOf("app_name" to "string"),
            required = listOf("app_name")
        ))

        tools.put(createFunctionTool(
            name = "press_home",
            description = "Navigate to the Android home screen",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "press_back",
            description = "Press the Android system back button to return to the previous screen",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "show_recents",
            description = "Open the Android recent applications overview",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "tap_element",
            description = "Tap or click on a visible UI element by its accessibility identifier or label",
            parameters = mapOf("element_id" to "string"),
            required = listOf("element_id")
        ))

        tools.put(createFunctionTool(
            name = "tap_coordinates",
            description = "Fallback: Tap screen coordinates when no accessibility identifier is available",
            parameters = mapOf("x" to "integer", "y" to "integer"),
            required = listOf("x", "y")
        ))

        tools.put(createFunctionTool(
            name = "type_text",
            description = "Type text into an active or focused input field",
            parameters = mapOf("text" to "string"),
            required = listOf("text")
        ))

        tools.put(createFunctionTool(
            name = "clear_text",
            description = "Clear all text inside the focused input field",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "scroll",
            description = "Scroll the active screen up or down",
            parameters = mapOf("direction" to "string"), // "up" or "down"
            required = listOf("direction")
        ))

        tools.put(createFunctionTool(
            name = "swipe",
            description = "Perform a directional swipe gesture across the screen",
            parameters = mapOf("start_x" to "integer", "start_y" to "integer", "end_x" to "integer", "end_y" to "integer", "duration" to "integer"),
            required = listOf("start_x", "start_y", "end_x", "end_y")
        ))

        tools.put(createFunctionTool(
            name = "long_press",
            description = "Long-press a UI element on screen",
            parameters = mapOf("element_id" to "string"),
            required = listOf("element_id")
        ))

        tools.put(createFunctionTool(
            name = "get_current_screen",
            description = "Read current screen package, activity, and visible elements",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "get_accessibility_tree",
            description = "Extract full structured accessibility node hierarchy of the active window",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "take_screenshot",
            description = "Capture the visible screen as an image for visual analysis",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "get_notifications",
            description = "Retrieve recent active Android notifications",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "open_notification",
            description = "Open or act upon a specific notification by its ID",
            parameters = mapOf("id" to "string"),
            required = listOf("id")
        ))

        tools.put(createFunctionTool(
            name = "set_volume",
            description = "Set system media volume to a specific percentage (0 to 100)",
            parameters = mapOf("level" to "integer"),
            required = listOf("level")
        ))

        tools.put(createFunctionTool(name = "increase_volume", description = "Increase system volume by one step", parameters = emptyMap()))
        tools.put(createFunctionTool(name = "decrease_volume", description = "Decrease system volume by one step", parameters = emptyMap()))

        tools.put(createFunctionTool(
            name = "set_brightness",
            description = "Set screen brightness percentage (0 to 100)",
            parameters = mapOf("level" to "integer"),
            required = listOf("level")
        ))

        tools.put(createFunctionTool(name = "enable_wifi", description = "Turn on Wi-Fi connection", parameters = emptyMap()))
        tools.put(createFunctionTool(name = "disable_wifi", description = "Turn off Wi-Fi connection", parameters = emptyMap()))
        tools.put(createFunctionTool(name = "enable_bluetooth", description = "Turn on Bluetooth adapter", parameters = emptyMap()))
        tools.put(createFunctionTool(name = "disable_bluetooth", description = "Turn off Bluetooth adapter", parameters = emptyMap()))
        tools.put(createFunctionTool(name = "open_settings", description = "Open Android system settings", parameters = emptyMap()))

        tools.put(createFunctionTool(
            name = "create_alarm",
            description = "Create a clock alarm for a specific time with message",
            parameters = mapOf("time" to "string", "message" to "string"),
            required = listOf("time")
        ))

        tools.put(createFunctionTool(
            name = "create_timer",
            description = "Start a countdown timer for a duration in seconds",
            parameters = mapOf("duration_seconds" to "integer"),
            required = listOf("duration_seconds")
        ))

        tools.put(createFunctionTool(name = "play_media", description = "Resume or play current media playback", parameters = emptyMap()))
        tools.put(createFunctionTool(name = "pause_media", description = "Pause current media playback", parameters = emptyMap()))
        tools.put(createFunctionTool(name = "next_media", description = "Skip to next media track", parameters = emptyMap()))
        tools.put(createFunctionTool(name = "previous_media", description = "Go to previous media track", parameters = emptyMap()))

        tools.put(createFunctionTool(
            name = "web_search",
            description = "Search the web for up-to-date information, weather, scores, or news",
            parameters = mapOf("query" to "string"),
            required = listOf("query")
        ))

        tools.put(createFunctionTool(
            name = "save_file",
            description = "Create and save a text file in a mobile storage folder like Downloads or Documents",
            parameters = mapOf("file_name" to "string", "folder_name" to "string", "content" to "string"),
            required = listOf("file_name")
        ))

        tools.put(createFunctionTool(
            name = "create_folder",
            description = "Create a directory or folder in mobile storage or inside Downloads/Documents",
            parameters = mapOf("folder_name" to "string", "parent_dir" to "string"),
            required = listOf("folder_name")
        ))

        tools.put(createFunctionTool(
            name = "list_storage_files",
            description = "List files and folders in mobile storage or in a specific folder like Downloads",
            parameters = mapOf("folder_name" to "string")
        ))

        tools.put(createFunctionTool(
            name = "read_file",
            description = "Read the contents of a text file in mobile storage or Downloads",
            parameters = mapOf("file_name" to "string", "folder_name" to "string"),
            required = listOf("file_name")
        ))

        tools.put(createFunctionTool(
            name = "alone_settings",
            description = "Control ALONE assistant settings (open settings, enable or disable wake word, check permissions, set as default assistant)",
            parameters = mapOf("action" to "string"),
            required = listOf("action")
        ))

        tools.put(createFunctionTool(
            name = "list_applications",
            description = "List installed applications on the Android device. Can filter by type: 'system', 'user', 'launchable', or 'all' (e.g., 'list system applications', 'list installed apps', 'what apps do I have'). ALWAYS use this tool when the user asks to list or show applications installed on their device.",
            parameters = mapOf("type" to "string")
        ))

        tools.put(createFunctionTool(
            name = "call.contact",
            description = "Initiate an outgoing phone call to a contact or phone number. Supports DIRECT_CALL, OPEN_PHONE, and OPEN_PHONE_AND_CALL modes.",
            parameters = mapOf(
                "contact_name" to "string",
                "mode" to "string",
                "open_phone" to "boolean",
                "phone_number" to "string"
            ),
            required = listOf("contact_name")
        ))

        tools.put(createFunctionTool(
            name = "accessibility.check_state",
            description = "Check if Android AccessibilityService is enabled and active for ALONE",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "accessibility.read_ui",
            description = "Read visible screen elements and text via AccessibilityService",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "accessibility.find_element",
            description = "Find a UI element by text, ID, or description",
            parameters = mapOf("target" to "string"),
            required = listOf("target")
        ))

        tools.put(createFunctionTool(
            name = "accessibility.click",
            description = "Click or tap a visible UI element by target text, ID, or description",
            parameters = mapOf("target" to "string"),
            required = listOf("target")
        ))

        tools.put(createFunctionTool(
            name = "accessibility.type",
            description = "Type text into an active editable field",
            parameters = mapOf("text" to "string", "target" to "string"),
            required = listOf("text")
        ))

        tools.put(createFunctionTool(
            name = "accessibility.scroll",
            description = "Scroll the active screen forward or backward",
            parameters = mapOf("forward" to "boolean")
        ))

        tools.put(createFunctionTool(
            name = "accessibility.swipe",
            description = "Perform a swipe gesture across screen coordinates",
            parameters = mapOf("start_x" to "number", "start_y" to "number", "end_x" to "number", "end_y" to "number"),
            required = listOf("start_x", "start_y", "end_x", "end_y")
        ))

        tools.put(createFunctionTool(
            name = "accessibility.verify",
            description = "Verify that expected text or UI element is visible on screen",
            parameters = mapOf("expected_text" to "string"),
            required = listOf("expected_text")
        ))

        // GitHub Cloud Automation Tools
        tools.put(createFunctionTool(
            name = "github_list_repositories",
            description = "List all authorized GitHub repositories for the connected user account.",
            parameters = emptyMap()
        ))

        tools.put(createFunctionTool(
            name = "github_inspect_repository",
            description = "Inspect repository architecture, directory tree, default branch, language breakdown, and README preview.",
            parameters = mapOf("repository" to "string"),
            required = listOf("repository")
        ))

        tools.put(createFunctionTool(
            name = "github_list_issues",
            description = "List issues in an authorized GitHub repository (e.g. 'arc-cloud', 'navya-ai-agent').",
            parameters = mapOf("repository" to "string", "state" to "string"),
            required = listOf("repository")
        ))

        tools.put(createFunctionTool(
            name = "github_create_issue",
            description = "Create a new issue in an authorized GitHub repository.",
            parameters = mapOf("repository" to "string", "title" to "string", "body" to "string"),
            required = listOf("repository", "title")
        ))

        tools.put(createFunctionTool(
            name = "github_list_pull_requests",
            description = "List open or closed pull requests in an authorized repository.",
            parameters = mapOf("repository" to "string", "state" to "string"),
            required = listOf("repository")
        ))

        tools.put(createFunctionTool(
            name = "github_create_pull_request",
            description = "Create a pull request on an authorized repository.",
            parameters = mapOf("repository" to "string", "title" to "string", "head" to "string", "base" to "string", "body" to "string"),
            required = listOf("repository", "title", "head")
        ))

        tools.put(createFunctionTool(
            name = "github_list_branches",
            description = "List Git branches and commit SHAs for an authorized repository.",
            parameters = mapOf("repository" to "string"),
            required = listOf("repository")
        ))

        tools.put(createFunctionTool(
            name = "github_get_file",
            description = "Read file contents from an authorized repository branch.",
            parameters = mapOf("repository" to "string", "path" to "string", "ref" to "string"),
            required = listOf("repository", "path")
        ))

        tools.put(createFunctionTool(
            name = "github_execute_task",
            description = "Execute an autonomous software engineering cloud task on an authorized repository.",
            parameters = mapOf("prompt" to "string", "repository" to "string", "base_branch" to "string"),
            required = listOf("prompt")
        ))

        return tools
    }

    private fun createFunctionTool(
        name: String,
        description: String,
        parameters: Map<String, String>,
        required: List<String> = emptyList()
    ): JSONObject {
        val props = JSONObject()
        for ((key, type) in parameters) {
            props.put(key, JSONObject().put("type", type))
        }

        val paramObj = JSONObject().apply {
            put("type", "object")
            put("properties", props)
            if (required.isNotEmpty()) {
                put("required", JSONArray(required))
            }
        }

        val funcObj = JSONObject().apply {
            put("name", name)
            put("description", description)
            put("parameters", paramObj)
        }

        return JSONObject().apply {
            put("type", "function")
            put("function", funcObj)
        }
    }
}

typealias MistralToolDefinitions = StoneToolDefinitions
