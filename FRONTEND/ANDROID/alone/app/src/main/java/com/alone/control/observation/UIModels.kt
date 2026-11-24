package com.alone.control.observation

import android.graphics.Rect

/**
 * Normalized UI Element exposed by the observation layer to Control Stone agents.
 * Favors semantic descriptors (contentDescription, text, resourceId) over raw coordinates.
 */
data class UIElement(
    val id: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val className: String? = null,
    val packageName: String? = null,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val bounds: Rect? = null,
    val isScrollable: Boolean = false
) {
    /**
     * Checks if element matches a search text either via displayed text or content description.
     */
    fun matchesSemantic(query: String, partialMatch: Boolean = true): Boolean {
        val q = query.trim().lowercase()
        val t = text?.lowercase() ?: ""
        val d = contentDescription?.lowercase() ?: ""
        val res = id?.lowercase() ?: ""

        return if (partialMatch) {
            t.contains(q) || d.contains(q) || res.contains(q)
        } else {
            t == q || d == q || res == q
        }
    }

    val centerX: Int get() = bounds?.centerX() ?: 0
    val centerY: Int get() = bounds?.centerY() ?: 0
}

/**
 * Snapshot of observed Android active window and UI hierarchy.
 */
data class UIState(
    val packageName: String? = null,
    val activityName: String? = null,
    val elements: List<UIElement> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val screenType: String = "general"
) {
    fun findElementByText(query: String, partial: Boolean = true): UIElement? {
        return elements.firstOrNull { it.text?.contains(query, ignoreCase = partial) == true }
    }

    fun findElementByDescription(query: String, partial: Boolean = true): UIElement? {
        return elements.firstOrNull { it.contentDescription?.contains(query, ignoreCase = partial) == true }
    }

    fun findElementById(resId: String): UIElement? {
        return elements.firstOrNull { it.id?.contains(resId, ignoreCase = true) == true }
    }

    fun findElementBySemantic(query: String, partial: Boolean = true): UIElement? {
        return elements.firstOrNull { it.matchesSemantic(query, partial) }
    }

    fun findFirstClickable(className: String? = null): UIElement? {
        return elements.firstOrNull { el ->
            el.clickable && (className == null || el.className?.contains(className, ignoreCase = true) == true)
        }
    }

    fun findFirstEditable(): UIElement? {
        return elements.firstOrNull { it.editable || it.className?.contains("EditText", ignoreCase = true) == true }
    }
}
