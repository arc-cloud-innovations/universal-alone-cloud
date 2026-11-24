package com.alone.vision

import java.util.UUID

/**
 * Snapshot of the current Android screen context for Stone 4.0.
 */
data class ScreenContext(
    val screenId: String = "scr_${UUID.randomUUID().toString().take(8)}",
    val packageName: String?,
    val appName: String?,
    val width: Int,
    val height: Int,
    val orientation: String = "portrait",
    val timestamp: Long = System.currentTimeMillis(),
    val elements: List<UIElement> = emptyList(),
    val visibleText: List<String> = emptyList(),
    val screenState: String = "unknown",
    val isSensitive: Boolean = false,
    val redactedFields: List<String> = emptyList()
)
