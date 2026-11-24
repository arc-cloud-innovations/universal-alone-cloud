package com.alone.device.accessibility

import com.alone.accessibility.AloneAccessibilityService

/**
 * Monitors active window transitions, package changes, and UI updates (Section 9, 10).
 */
class AccessibilityEventMonitor {

    fun getCurrentPackage(): String {
        return AloneAccessibilityService.instance?.currentForegroundPackage ?: ""
    }

    fun getCurrentActivity(): String {
        return AloneAccessibilityService.instance?.currentActivityName ?: ""
    }

    fun isAccessibilityActive(): Boolean {
        return AloneAccessibilityService.instance != null
    }
}
