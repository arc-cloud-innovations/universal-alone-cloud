package com.alone.vision

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService

/**
 * On-demand ScreenCaptureManager for Stone 4.0 Vision (Section 4).
 * Captures screen metadata and hierarchy strictly on explicit user instruction or verification.
 */
class ScreenCaptureManager(private val context: Context) {

    fun capture(): ScreenContext {
        val a11y = AloneAccessibilityService.instance
        val pkg = a11y?.currentForegroundPackage?.ifBlank { "System" } ?: "System"
        val metrics = context.resources.displayMetrics
        val bridge = AccessibilityBridge(a11y)
        val elements = bridge.readHierarchy()
        val visibleTexts = elements.mapNotNull { it.text ?: it.contentDescription }

        return ScreenContext(
            packageName = pkg,
            appName = pkg.substringAfterLast("."),
            width = metrics.widthPixels,
            height = metrics.heightPixels,
            elements = elements,
            visibleText = visibleTexts,
            screenState = "active_screen"
        )
    }
}
