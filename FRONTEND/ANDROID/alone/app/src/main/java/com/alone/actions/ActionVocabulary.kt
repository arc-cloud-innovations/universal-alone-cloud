package com.alone.actions

import java.util.Locale

/**
 * Stable action vocabulary for ALONE ALONE Brain Agent execution.
 * Standardizes action names across local and remote planners, tool registry, and execution engines.
 */
object ActionVocabulary {
    const val OPEN_APPLICATION = "OPEN_APPLICATION"
    const val WAIT_FOR_APPLICATION = "WAIT_FOR_APPLICATION"
    const val OBSERVE_SCREEN = "OBSERVE_SCREEN"
    const val FIND_UI_ELEMENT = "FIND_UI_ELEMENT"
    const val ACTIVATE_UI_ELEMENT = "ACTIVATE_UI_ELEMENT"
    const val CLICK_UI_ELEMENT = "CLICK_UI_ELEMENT"
    const val TYPE_TEXT = "TYPE_TEXT"
    const val CLEAR_TEXT = "CLEAR_TEXT"
    const val SUBMIT_SEARCH = "SUBMIT_SEARCH"
    const val SCROLL = "SCROLL"
    const val SELECT_RESULT = "SELECT_RESULT"
    const val BACK = "BACK"
    const val HOME = "HOME"
    const val VERIFY = "VERIFY"

    // Backward-compatible synonyms
    const val OPEN_APP = "OPEN_APP"
    const val APP_SEARCH = "APP_SEARCH"
    const val OPEN_AND_SEARCH = "OPEN_AND_SEARCH"
    const val VERIFY_SEARCH = "VERIFY_SEARCH"

    val ALL_STANDARD_ACTIONS: Set<String> = setOf(
        OPEN_APPLICATION,
        WAIT_FOR_APPLICATION,
        OBSERVE_SCREEN,
        FIND_UI_ELEMENT,
        ACTIVATE_UI_ELEMENT,
        CLICK_UI_ELEMENT,
        TYPE_TEXT,
        CLEAR_TEXT,
        SUBMIT_SEARCH,
        SCROLL,
        SELECT_RESULT,
        BACK,
        HOME,
        VERIFY,
        OPEN_APP,
        APP_SEARCH,
        OPEN_AND_SEARCH,
        VERIFY_SEARCH
    )

    fun normalize(actionName: String): String {
        val trimmed = actionName.trim().uppercase(Locale.ROOT)
            .replace("-", "_")
            .replace(" ", "_")
        return when (trimmed) {
            "OPEN_APP" -> OPEN_APPLICATION
            "CLICK_ELEMENT" -> CLICK_UI_ELEMENT
            "READ_SCREEN" -> OBSERVE_SCREEN
            "PRESS_BACK" -> BACK
            "PRESS_HOME" -> HOME
            else -> trimmed
        }
    }
}
