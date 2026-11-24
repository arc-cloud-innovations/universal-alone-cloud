package com.alone.vision

import android.graphics.Rect

/**
 * Represents a normalized UI element on the Android screen (Stone 4.0).
 */
data class UIElement(
    val id: String,
    val type: String, // button, text, image, input, checkbox, radio, switch, list, card, dialog, tab, icon, container, unknown
    val text: String?,
    val contentDescription: String?,
    val resourceId: String?,
    val bounds: Rect,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val focused: Boolean = false,
    val scrollable: Boolean = false,
    val confidence: Float = 1.0f
) {
    val centerX: Int get() = bounds.centerX()
    val centerY: Int get() = bounds.centerY()
    val width: Int get() = bounds.width()
    val height: Int get() = bounds.height()
    val area: Int get() = width * height

    fun contains(x: Int, y: Int): Boolean = bounds.contains(x, y)
}
