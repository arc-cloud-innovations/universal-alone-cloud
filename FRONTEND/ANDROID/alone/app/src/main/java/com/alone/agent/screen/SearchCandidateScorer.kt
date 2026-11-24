package com.alone.agent.screen

import java.util.Locale

/**
 * Evaluates and scores UI candidates for search controls and search input fields.
 * Guarantees that search detection does not depend on simple text equality alone,
 * combining text, contentDescription, viewId, className, editable/clickable state, and context.
 */
object SearchCandidateScorer {

    private val NEGATIVE_KEYWORDS = setOf(
        "close", "cancel", "clear", "back", "home", "settings",
        "profile", "account", "overflow", "more options", "delete", "remove"
    )

    /**
     * Scores how likely an element is to be a search trigger/control (e.g. search icon/button).
     */
    fun scoreSearchControl(element: UiElement): Int {
        var score = 0
        val text = element.text.trim().lowercase(Locale.ROOT)
        val desc = element.contentDescription.trim().lowercase(Locale.ROOT)
        val viewId = (element.viewId ?: element.id).lowercase(Locale.ROOT)
        val className = element.className.lowercase(Locale.ROOT)

        // 1. Negative filtering
        if (NEGATIVE_KEYWORDS.any { desc.contains(it) || text.contains(it) || viewId.contains(it) }) {
            return -100
        }

        // 2. ContentDescription scoring
        if (desc == "search" || desc == "search youtube" || desc == "search google" || desc == "search here") {
            score += 60
        } else if (desc.contains("search") || desc.contains("find")) {
            score += 40
        }

        // 3. View ID scoring
        if (viewId.contains("search_button") || viewId.contains("menu_search") || viewId.contains("search_bar")) {
            score += 50
        } else if (viewId.contains("search") || viewId.contains("query")) {
            score += 35
        }

        // 4. Text label scoring
        if (text == "search" || text.startsWith("search ")) {
            score += 35
        } else if (text.contains("search")) {
            score += 20
        }

        // 5. Interactive capabilities
        if (element.isClickable) score += 20
        if (element.isFocusable) score += 10

        // 6. Role & Class suitability
        if (element.role == UiElementRole.IMAGE_BUTTON || className.contains("imagebutton")) score += 15
        if (element.role == UiElementRole.BUTTON || className.contains("button")) score += 10
        if (className.contains("imageview") && element.isClickable) score += 15

        return score
    }

    /**
     * Scores how likely an element is to be the active editable search input field.
     */
    fun scoreSearchInput(element: UiElement): Int {
        var score = 0
        val text = element.text.trim().lowercase(Locale.ROOT)
        val desc = element.contentDescription.trim().lowercase(Locale.ROOT)
        val viewId = (element.viewId ?: element.id).lowercase(Locale.ROOT)
        val className = element.className.lowercase(Locale.ROOT)

        // 1. Mandatory editable requirement
        if (!element.isEditable && element.role != UiElementRole.EDIT_TEXT && element.role != UiElementRole.SEARCH_FIELD) {
            return -50
        }
        score += 50

        // 2. Focused state bonus
        if (element.isFocused) score += 30

        // 3. Class name verification
        if (className.contains("edittext") || className.contains("searchautocomplete")) {
            score += 25
        }

        // 4. View ID verification
        if (viewId.contains("search_src_text") || viewId.contains("search_input") || viewId.contains("search_edit_frame")) {
            score += 40
        } else if (viewId.contains("search") || viewId.contains("query")) {
            score += 25
        }

        // 5. Semantic description / hint
        if (desc.contains("search") || text.contains("search") || desc.contains("query") || text.contains("query")) {
            score += 30
        }

        if (element.isFocusable) score += 15
        if (element.isEnabled) score += 10

        return score
    }
}
