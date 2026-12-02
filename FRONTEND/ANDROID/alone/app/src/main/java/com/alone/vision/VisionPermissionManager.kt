package com.alone.vision

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService

/**
 * Validates system permissions required for Stone 4.0 Vision (Section 4).
 */
class VisionPermissionManager(private val context: Context) {

    fun isAccessibilityEnabled(): Boolean {
        return AloneAccessibilityService.isEnabled(context)
    }

    fun canCaptureScreen(): Boolean {
        // Safe check: capture allowed if accessibility is enabled
        return isAccessibilityEnabled()
    }
}
