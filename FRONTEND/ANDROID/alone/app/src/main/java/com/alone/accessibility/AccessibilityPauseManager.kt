package com.alone.accessibility

import android.content.Context
import android.util.Log

/**
 * Manages runtime pausing and restrictions of ALONE's accessibility automation.
 *
 * Core rule:
 * - Does NOT attempt to programmatically hide ALONE from Android's accessibility settings.
 * - Does NOT spoof service identity or tamper with other apps.
 * - Simply halts ALONE's own automation and event processing when in restricted/paused mode.
 */
class AccessibilityPauseManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "A11yPauseManager"

        @Volatile
        private var instance: AccessibilityPauseManager? = null

        fun getInstance(context: Context): AccessibilityPauseManager {
            return instance ?: synchronized(this) {
                instance ?: AccessibilityPauseManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    @Volatile
    var isPausedForSensitiveApp: Boolean = false
        private set

    fun pauseForSensitiveApp(packageName: String) {
        if (!isPausedForSensitiveApp) {
            isPausedForSensitiveApp = true
            Log.i(TAG, "ALONE Accessibility paused for sensitive application: $packageName")
        }
    }

    fun resumeFromSensitiveApp() {
        if (isPausedForSensitiveApp) {
            isPausedForSensitiveApp = false
            Log.i(TAG, "ALONE Accessibility resumed from sensitive app state.")
        }
    }

    fun isActionPermitted(): Boolean {
        return !isPausedForSensitiveApp
    }
}
