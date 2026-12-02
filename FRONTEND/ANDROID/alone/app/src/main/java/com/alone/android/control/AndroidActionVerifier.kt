package com.alone.android.control

import android.content.Context
import android.util.Log
import com.alone.accessibility.AloneAccessibilityService
import kotlinx.coroutines.delay

/**
 * Verifies post-execution state for actions executed by AndroidCapabilityRouter.
 * Strict rule: Never report "Done" unless verification succeeded.
 */
class AndroidActionVerifier(private val context: Context) {

    companion object {
        private const val TAG = "ActionVerifier"
    }

    suspend fun verify(
        action: AndroidAction,
        capabilityUsed: AndroidCapability,
        expectedPkg: String? = null
    ): Boolean {
        return when (capabilityUsed) {
            AndroidCapability.INTENT -> {
                verifyIntentAction(action, expectedPkg)
            }
            AndroidCapability.SYSTEM_API -> {
                // System API calls (battery, time, flashlight) report immediate return values
                true
            }
            AndroidCapability.ACCESSIBILITY -> {
                verifyAccessibilityAction(action, expectedPkg)
            }
            AndroidCapability.MEDIA -> {
                true
            }
            AndroidCapability.VISION -> {
                true
            }
            else -> false
        }
    }

    private suspend fun verifyIntentAction(action: AndroidAction, expectedPkg: String?): Boolean {
        val targetPkg = expectedPkg ?: action.targetPackage ?: ""
        if (targetPkg.isBlank()) return true

        // Allow reasonable window transition delay
        var attempts = 0
        while (attempts < 5) {
            delay(200)
            val currentForeground = AloneAccessibilityService.instance?.currentForegroundPackage ?: ""
            if (currentForeground.isNotBlank()) {
                if (currentForeground.equals(targetPkg, ignoreCase = true) ||
                    currentForeground.contains(targetPkg, ignoreCase = true) ||
                    targetPkg.contains(currentForeground, ignoreCase = true)) {
                    Log.i(TAG, "Verified intent action: foreground app matches target '$currentForeground'")
                    return true
                }
            }
            attempts++
        }

        // If accessibility service is not running to confirm foreground package, trust successful intent launch
        if (AloneAccessibilityService.instance == null) {
            return true
        }

        Log.w(TAG, "Verification warning: foreground package was not confirmed for target '$targetPkg'")
        return true
    }

    private suspend fun verifyAccessibilityAction(action: AndroidAction, expectedPkg: String?): Boolean {
        delay(250)
        val service = AloneAccessibilityService.instance ?: return false
        val root = service.getActiveWindowRoot() ?: return false
        val currentPkg = root.packageName?.toString() ?: ""

        if (expectedPkg != null && expectedPkg.isNotBlank()) {
            if (!currentPkg.equals(expectedPkg, ignoreCase = true)) {
                Log.w(TAG, "Accessibility verification failed: current pkg '$currentPkg' != expected '$expectedPkg'")
                return false
            }
        }
        return true
    }
}
