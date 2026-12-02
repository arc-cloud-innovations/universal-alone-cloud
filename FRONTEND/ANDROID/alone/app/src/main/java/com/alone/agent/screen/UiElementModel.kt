package com.alone.agent.screen

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Semantic role of visible UI controls on screen.
 */
enum class UiElementRole {
    BUTTON,
    SWITCH,
    CHECKBOX,
    EDIT_TEXT,
    TEXT_VIEW,
    IMAGE_BUTTON,
    LIST_ITEM,
    TAB,
    MENU_ITEM,
    SLIDER,
    CONTAINER,
    VIDEO_CARD,
    MEDIA_ITEM,
    SEARCH_FIELD,
    SUBMIT_BUTTON,
    UNKNOWN
}

/**
 * Structured model representing a single visible UI control or text element.
 */
data class UiElement(
    val id: String = "",
    val text: String = "",
    val contentDescription: String = "",
    val role: UiElementRole = UiElementRole.UNKNOWN,
    val className: String = "",
    val clickable: Boolean = false,
    val longClickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val checkable: Boolean = false,
    val isChecked: Boolean = false,
    val isSelected: Boolean = false,
    val isEnabled: Boolean = true,
    val isVisible: Boolean = true,
    val bounds: Rect = Rect(),
    val node: AccessibilityNodeInfo? = null
) {
    val viewId: String? get() = id.ifBlank { null }
    val isClickable: Boolean get() = clickable
    val isEditable: Boolean get() = editable
    val isFocusable: Boolean get() = node?.isFocusable ?: false
    val isFocused: Boolean get() = node?.isFocused ?: false
    val actions: List<String> get() = node?.actionList?.map { it.id.toString() } ?: emptyList()

    constructor(
        id: String? = null,
        text: String? = null,
        contentDescription: String? = null,
        viewId: String? = null,
        className: String? = null,
        isClickable: Boolean = false,
        isFocusable: Boolean = false,
        isEditable: Boolean = false,
        isEnabled: Boolean = true,
        bounds: Rect? = null,
        actions: List<String> = emptyList(),
        role: UiElementRole = UiElementRole.UNKNOWN,
        node: AccessibilityNodeInfo? = null
    ) : this(
        id = viewId ?: id ?: "",
        text = text ?: "",
        contentDescription = contentDescription ?: "",
        role = role,
        className = className ?: "",
        clickable = isClickable,
        editable = isEditable,
        isEnabled = isEnabled,
        bounds = bounds ?: Rect(),
        node = node
    )

    /**
     * Best human-readable label for this control.
     */
    val semanticLabel: String
        get() {
            if (text.isNotBlank()) return text.trim()
            if (contentDescription.isNotBlank()) return contentDescription.trim()
            val shortId = id.substringAfterLast("/").substringAfterLast(":id/")
            if (shortId.isNotBlank() && !shortId.all { it.isDigit() }) {
                return shortId.replace("_", " ").replaceFirstChar { it.uppercase() }
            }
            return role.name.lowercase().replaceFirstChar { it.uppercase() }
        }

    /**
     * Checks if this element represents a media card or video result.
     */
    val isMediaCard: Boolean
        get() {
            if (role == UiElementRole.VIDEO_CARD || role == UiElementRole.MEDIA_ITEM) return true
            val l = semanticLabel.lowercase()
            val c = className.lowercase()
            val i = id.lowercase()
            return (clickable && (
                    l.contains("minute") || l.contains("hour") || l.contains("views") ||
                            l.contains("ago") || i.contains("video") || i.contains("thumbnail") ||
                            i.contains("player") || c.contains("videoview") || c.contains("player")
                    ))
        }

    /**
     * Checks if this element matches a user search term or intent.
     */
    fun matchesQuery(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isBlank()) return false
        val label = semanticLabel.lowercase()
        val desc = contentDescription.lowercase()
        val txt = text.lowercase()
        val elemId = id.lowercase()

        // Direct equality or substring
        if (label == q || txt == q || desc == q) return true
        if (label.contains(q) || txt.contains(q) || desc.contains(q)) return true

        // Clean query of prefixes like "the ", "option", "button"
        val cleanQ = q.replace(Regex("^(the|a|an)\\s+"), "")
            .replace(Regex("\\s+(option|button|tab|item|field|box)$"), "")
            .trim()
        if (cleanQ.isNotBlank() && (label.contains(cleanQ) || desc.contains(cleanQ) || txt.contains(cleanQ))) {
            return true
        }

        // Check word matching
        val words = cleanQ.split(" ").filter { it.length > 2 }
        if (words.isNotEmpty() && words.all { label.contains(it) || desc.contains(it) || txt.contains(it) }) {
            return true
        }

        // Semantic synonym checking for search
        val isSearchQuery = cleanQ in listOf("search", "find", "magnifying glass", "lookup", "query", "search option") ||
                cleanQ.contains("search") || cleanQ.contains("find")
        if (isSearchQuery) {
            val isSearchElement = label.contains("search") || label.contains("find") ||
                    desc.contains("search") || desc.contains("find") ||
                    elemId.contains("search") || elemId.contains("find") ||
                    role == UiElementRole.SEARCH_FIELD
            if (isSearchElement) return true
        }

        // Semantic synonym checking for creation
        val isCreationQuery = cleanQ in listOf("new", "create", "add", "compose", "plus", "+") ||
                cleanQ.contains("create") || cleanQ.contains("new") || cleanQ.contains("compose") || cleanQ.contains("add")
        if (isCreationQuery) {
            val isCreationElement = label in listOf("new", "create", "add", "compose", "+") ||
                    label.contains("create") || label.contains("new") || label.contains("add") || label.contains("compose") ||
                    desc.contains("add") || desc.contains("create") || desc.contains("new") || desc.contains("compose") ||
                    elemId.contains("add") || elemId.contains("new") ||
                    elemId.contains("fab") || elemId.contains("create")
            if (isCreationElement) return true
        }

        // Semantic synonym checking for submit / send
        val isSubmitQuery = cleanQ in listOf("submit", "send", "enter", "go", "done", "paper plane", "search button") ||
                cleanQ.contains("submit") || cleanQ.contains("send")
        if (isSubmitQuery) {
            val isSubmitElement = label in listOf("submit", "send", "enter", "go", "done", "search") ||
                    desc.contains("submit") || desc.contains("send") || desc.contains("search") ||
                    elemId.contains("submit") || elemId.contains("send") || elemId.contains("enter") ||
                    role == UiElementRole.SUBMIT_BUTTON
            if (isSubmitElement) return true
        }

        // Semantic synonym checking for video / media
        val isMediaQuery = cleanQ in listOf("video", "watch", "play", "movie", "clip", "result", "first video", "first result") ||
                cleanQ.contains("video") || cleanQ.contains("watch") || cleanQ.contains("movie")
        if (isMediaQuery && isMediaCard) {
            return true
        }

        // Semantic synonym checking for menu
        val isMenuQuery = cleanQ in listOf("menu", "more", "options", "overflow", "three dots", "settings") ||
                cleanQ.contains("menu") || cleanQ.contains("more options")
        if (isMenuQuery) {
            val isMenuElement = label.contains("more") || label.contains("menu") || label.contains("option") ||
                    desc.contains("more") || desc.contains("menu") || desc.contains("option") ||
                    elemId.contains("menu") || elemId.contains("more") ||
                    role == UiElementRole.MENU_ITEM
            if (isMenuElement) return true
        }

        // Semantic synonym checking for back navigation
        val isBackQuery = cleanQ in listOf("back", "navigate up", "return", "go back") || cleanQ.contains("back")
        if (isBackQuery) {
            val isBackElement = desc.contains("back") || desc.contains("navigate up") || label.contains("back") ||
                    elemId.contains("back") || elemId.contains("up")
            if (isBackElement) return true
        }

        return false
    }
}
