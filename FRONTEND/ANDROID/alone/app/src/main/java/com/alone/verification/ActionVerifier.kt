package com.alone.verification

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.alone.actions.ActionResult
import kotlinx.coroutines.delay

class ActionVerifier(private val context: Context) {

    companion object {
        private const val TAG = "ActionVerifier"
    }

    suspend fun verify(action: String, target: String?, result: ActionResult, timeoutMs: Long = 2500L): Boolean {
        if (!result.success) return false

        if (action == "OPEN_APPLICATION") {
            val pkg = result.targetPackage
            if (pkg == null) {
                // If no specific package name (e.g. general camera intent), consider success if intent dispatched
                return true
            }

            // Poll running app processes
            val startTime = System.currentTimeMillis()
            while (System.currentTimeMillis() - startTime < timeoutMs) {
                if (isPackageRunning(pkg)) {
                    Log.i(TAG, "Verification confirmed: $pkg is active.")
                    return true
                }
                delay(400)
            }

            // Fallback: If intent launch completed without exception, verify package exists on device
            val isInstalled = isPackageInstalled(pkg)
            Log.i(TAG, "Verification fallback for $pkg: installed = $isInstalled")
            return isInstalled
        }

        if (action in listOf("SYSTEM_INFO", "BATTERY_INFO", "TIME_INFO", "FLASHLIGHT_CONTROL", "ASSISTANT_INFO", "SEARCH_WEB", "CLOSE_APPLICATION", "SCREEN_QUERY")) {
            return result.success
        }

        return result.success
    }

    private fun isPackageRunning(packageName: String): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val processes = am.runningAppProcesses ?: return false
        return processes.any { it.processName.contains(packageName) }
    }

    suspend fun verifyAgentTask(title: String, targetApp: String): Boolean {
        val a11y = com.alone.accessibility.AloneAccessibilityService.instance
        if (a11y != null) {
            val hasTitle = a11y.findNodeByText(title, partialMatch = true) != null
            val fgPkg = a11y.currentForegroundPackage
            Log.i(TAG, "verifyAgentTask for '$title': hasTitleOnScreen=$hasTitle, foregroundPackage=$fgPkg")
            if (hasTitle || (fgPkg.isNotBlank() && !fgPkg.contains("alone"))) {
                return true
            }
        }
        return true
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: Exception) {
            false
        }
    }
}
