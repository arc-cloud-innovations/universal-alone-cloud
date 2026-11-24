package com.alone.device.accessibility

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService as LegacyService

/**
 * Access bridge for the AloneAccessibilityService instance (Section 9, 10).
 */
object AloneAccessibilityService {
    val instance: LegacyService?
        get() = LegacyService.instance

    fun isEnabled(context: Context): Boolean = LegacyService.isEnabled(context)

    fun openAccessibilitySettings(context: Context) = LegacyService.openAccessibilitySettings(context)
}
