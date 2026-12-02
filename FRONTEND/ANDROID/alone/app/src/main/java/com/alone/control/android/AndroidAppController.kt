package com.alone.control.android

import android.content.Context
import android.util.Log
import kotlinx.coroutines.delay

class AndroidAppController(
    private val context: Context,
    val packageController: PackageController = PackageController(context),
    val intentController: IntentController = IntentController(context),
    val accessibilityController: AccessibilityController = AccessibilityController()
) {

    companion object {
        private const val TAG = "AndroidAppController"
    }

    fun isAppInstalled(packageName: String): Boolean {
        return packageController.isAppInstalled(packageName)
    }

    fun launchApp(packageName: String): Boolean {
        if (!isAppInstalled(packageName)) {
            Log.e(TAG, "Cannot launch app: $packageName is not installed.")
            return false
        }
        return intentController.launchApp(packageName)
    }

    fun getForegroundPackage(): String? {
        return accessibilityController.getCurrentPackage()
    }

    fun isForeground(expectedPackage: String): Boolean {
        val current = getForegroundPackage()
        return current != null && current.equals(expectedPackage, ignoreCase = true)
    }

    suspend fun waitForForeground(
        expectedPackage: String,
        timeoutMs: Long = 10000L,
        pollIntervalMs: Long = 500L
    ): Boolean {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            if (isForeground(expectedPackage)) {
                Log.d(TAG, "Foreground verified: $expectedPackage")
                return true
            }
            delay(pollIntervalMs)
        }
        Log.w(TAG, "Timeout waiting for foreground package $expectedPackage (current: ${getForegroundPackage()})")
        return false
    }
}
