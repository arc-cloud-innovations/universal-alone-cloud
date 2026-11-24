package com.alone.control.features

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Category of detected on-screen application controls.
 */
enum class FeatureCategory {
    SEARCH,
    NAVIGATION,
    ACTION,
    MEDIA
}

/**
 * Structured target model representing an interactive controlling feature on screen.
 */
data class ControlFeatureTarget(
    val id: String,
    val name: String,
    val category: FeatureCategory,
    val bounds: Rect,
    val node: AccessibilityNodeInfo? = null
) {
    val centerX: Float get() = (bounds.left + bounds.right) / 2f
    val centerY: Float get() = (bounds.top + bounds.bottom) / 2f
}
