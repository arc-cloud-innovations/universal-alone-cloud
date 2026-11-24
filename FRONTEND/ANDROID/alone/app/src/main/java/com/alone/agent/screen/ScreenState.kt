package com.alone.agent.screen

/**
 * Normalized representation of the active Android screen state.
 * Extracted live from the active AccessibilityNodeInfo tree without retaining stale nodes.
 */
data class ScreenState(
    val packageName: String? = null,
    val applicationName: String? = null,
    val screenDescription: String? = null,
    val searchControls: List<UiElement> = emptyList(),
    val editableFields: List<UiElement> = emptyList(),
    val buttons: List<UiElement> = emptyList(),
    val clickableElements: List<UiElement> = emptyList(),
    val focusedElement: UiElement? = null,
    val visibleText: List<String> = emptyList(),
    val isResultsScreen: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
) {
    /**
     * Checks if any editable search input field is currently present on screen.
     */
    val hasSearchInput: Boolean
        get() = editableFields.isNotEmpty()

    /**
     * Finds the best active search input field (focused preferred, or first editable field).
     */
    val activeSearchField: UiElement?
        get() = focusedElement?.takeIf { it.isEditable } ?: editableFields.firstOrNull()

    /**
     * Checks if search results or media cards are detected.
     */
    val hasSearchResults: Boolean
        get() = isResultsScreen || clickableElements.any { it.isMediaCard }
}
