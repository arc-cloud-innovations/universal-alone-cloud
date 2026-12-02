package com.alone.android.control

import android.content.Context
import com.alone.security.SensitiveAppDetector

/**
 * Enforces the strict capability resolution order:
 * SYSTEM_API -> INTENT -> SPECIALIZED_ANDROID_API -> NOTIFICATION -> MEDIA -> ACCESSIBILITY -> VISION
 *
 * Accessibility is strictly a fallback capability, never the default.
 */
class AndroidCapabilityPolicy(
    private val context: Context,
    private val sensitiveAppDetector: SensitiveAppDetector = SensitiveAppDetector.getInstance(context)
) {

    /**
     * Resolves the safest, narrowest capability capable of executing the requested action.
     */
    fun selectCapability(action: AndroidAction, currentForegroundPkg: String? = null): AndroidCapability {
        val targetPkg = action.targetPackage ?: currentForegroundPkg ?: ""

        // 1. If target or foreground package is a sensitive application, reject high-risk capabilities
        if (targetPkg.isNotBlank() && sensitiveAppDetector.isSensitive(targetPkg)) {
            // Only allow safe intent launches to sensitive apps, never accessibility automation or screen reading
            return if (action.name.equals("OPEN_APP", ignoreCase = true) || action.name.equals("LAUNCH", ignoreCase = true)) {
                AndroidCapability.INTENT
            } else {
                AndroidCapability.NONE
            }
        }

        // 2. Can Android System API execute this? (Battery, Wi-Fi, Bluetooth, Flashlight, Volume, Settings)
        if (canExecuteViaSystemApi(action)) {
            return AndroidCapability.SYSTEM_API
        }

        // 3. Can Intent execute this? (Open app, Web search, View URL, Dial, Share, Navigation)
        if (canExecuteViaIntent(action)) {
            return AndroidCapability.INTENT
        }

        // 4. Can Media / Audio Session execute this? (Play, Pause, Next, Volume)
        if (canExecuteViaMedia(action)) {
            return AndroidCapability.MEDIA
        }

        // 5. If explicitly requested and safe, check Accessibility as fallback
        if (canExecuteViaAccessibility(action, targetPkg)) {
            return AndroidCapability.ACCESSIBILITY
        }

        // 6. Vision understanding fallback (only if screen reading permitted and safe)
        if (action.preferredCapability == AndroidCapability.VISION && !sensitiveAppDetector.isSensitive(targetPkg)) {
            return AndroidCapability.VISION
        }

        return AndroidCapability.NONE
    }

    fun isActionAllowed(action: AndroidAction, targetPkg: String?): Boolean {
        if (action.risk == AndroidActionRisk.BLOCKED) return false
        val pkg = targetPkg ?: action.targetPackage ?: ""
        if (pkg.isNotBlank() && sensitiveAppDetector.isSensitive(pkg)) {
            // Block sensitive modifications, PINs, OTPs, or automated taps
            return action.risk == AndroidActionRisk.READ_ONLY ||
                    (action.risk == AndroidActionRisk.LOW_RISK && action.name.equals("OPEN_APP", ignoreCase = true))
        }
        return true
    }

    private fun canExecuteViaSystemApi(action: AndroidAction): Boolean {
        val name = action.name.uppercase()
        return name in setOf(
            "BATTERY_INFO", "GET_BATTERY", "SYSTEM_INFO", "TIME_INFO",
            "FLASHLIGHT_CONTROL", "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "TOGGLE_FLASHLIGHT",
            "WIFI_INFO", "BLUETOOTH_INFO", "DEVICE_STATE", "VOLUME_GET"
        )
    }

    private fun canExecuteViaIntent(action: AndroidAction): Boolean {
        val name = action.name.uppercase()
        return name in setOf(
            "OPEN_APPLICATION", "OPEN_APP", "LAUNCH_APP", "LAUNCH",
            "SEARCH_WEB", "VIEW_URL", "OPEN_SETTINGS", "OPEN_MAPS", "DIAL_PHONE"
        )
    }

    private fun canExecuteViaMedia(action: AndroidAction): Boolean {
        val name = action.name.uppercase()
        return name in setOf(
            "MEDIA_PLAY", "MEDIA_PAUSE", "MEDIA_NEXT", "MEDIA_PREVIOUS",
            "VOLUME_SET", "VOLUME_UP", "VOLUME_DOWN"
        )
    }

    private fun canExecuteViaAccessibility(action: AndroidAction, targetPkg: String): Boolean {
        if (sensitiveAppDetector.isSensitive(targetPkg)) return false
        val name = action.name.uppercase()
        return name in setOf(
            "GLOBAL_HOME", "GLOBAL_BACK", "GLOBAL_RECENTS", "GLOBAL_NOTIFICATIONS",
            "CLICK_ELEMENT", "ENTER_TEXT", "SCROLL_FORWARD", "SCROLL_BACKWARD",
            "SEARCH_IN_APP", "YOUTUBE_SEARCH", "YOUTUBE_PLAY_FIRST"
        )
    }
}
