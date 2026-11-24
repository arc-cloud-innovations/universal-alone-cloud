package com.alone.actions

data class ActionResult(
    val success: Boolean,
    val action: String,
    val message: String,
    val targetPackage: String? = null
)

class ActionRegistry {
    private val registeredActions = mutableSetOf(
        "OPEN_APPLICATION",
        "CLOSE_APPLICATION",
        "SYSTEM_INFO",
        "BATTERY_INFO",
        "TIME_INFO",
        "FLASHLIGHT_CONTROL",
        "ASSISTANT_INFO",
        "SCREEN_QUERY",
        "SEARCH_WEB",
        "GOAL_AGENT",
        "TASK_CANCEL",
        "TASK_PAUSE",
        "TASK_RESUME",
        "SYSTEM_NAV",
        "SCROLL_SCREEN",
        "DEVICE_CONTROL",
        "SCREEN_CAPABILITIES",
        "SCREEN_READ",
        "SCREEN_CONTROL",
        "APP_DISCOVER",
        "APP_SEARCH",
        "APP_CONTROL",
        "SEARCH_FILES",
        "SEARCH_CONTACTS",
        "SEARCH_CALENDAR",
        "CREATE_CALENDAR_EVENT",
        "ANALYZE_SCREEN",
        "CONFIRM_ACTION",
        "CANCEL_ACTION",
        "OPEN_RESULT_ITEM",
        "CALL_CONTACT",
        "ANSWER_QUESTION",
        "MCP_TOOL",
        "CREATE_FOLDER",
        "SAVE_FILE",
        "SAVE_IMAGE",
        "LIST_STORAGE_FILES",
        "READ_FILE",
        "ALONE_SETTINGS",
        "YOUTUBE_SEARCH",
        "OPEN_AND_SEARCH",
        "DEVICE_INFO",
        "STORAGE_INFO",
        "RAM_INFO",
        "LIST_APPLICATIONS",
        "OPEN_SETTINGS",
        "OPEN_WIFI",
        "OPEN_BLUETOOTH",
        "OPEN_BATTERY_SETTINGS",
        "WAIT_FOR_APPLICATION",
        "OBSERVE_SCREEN",
        "FIND_UI_ELEMENT",
        "ACTIVATE_UI_ELEMENT",
        "CLICK_UI_ELEMENT",
        "TYPE_TEXT",
        "CLEAR_TEXT",
        "SUBMIT_SEARCH",
        "SELECT_RESULT",
        "BACK",
        "HOME",
        "VERIFY",
        "VERIFY_SEARCH"
    )

    fun isRegistered(action: String): Boolean = registeredActions.contains(action)

    fun register(action: String) {
        registeredActions.add(action)
    }
}
