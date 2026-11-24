package com.alone.screen

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import com.alone.accessibility.AloneAccessibilityService
import com.alone.voice.VoiceLogger

/**
 * Detects the currently active foreground application on the device.
 */
class CurrentAppDetector(private val context: Context) {

    fun getCurrentForegroundPackage(): String? {
        // 1. Accessibility Service (Highest accuracy)
        val a11y = AloneAccessibilityService.instance
        if (a11y != null) {
            val pkg = a11y.currentForegroundPackage
            if (pkg.isNotBlank() && !pkg.contains("alone", ignoreCase = true)) {
                return pkg
            }
        }

        // 2. ActivityManager fallback
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val processes = am?.runningAppProcesses
            val topProcess = processes?.firstOrNull { it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND }
            if (topProcess != null && !topProcess.processName.contains("alone", ignoreCase = true)) {
                return topProcess.processName
            }
        } catch (e: Exception) {
            VoiceLogger.error("SCREEN", "Error reading foreground processes: ${e.message}")
        }

        return null
    }

    fun getCurrentAppName(): String? {
        val pkg = getCurrentForegroundPackage() ?: return null
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            pkg
        }
    }
}
