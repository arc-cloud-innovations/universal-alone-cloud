package com.alone.foreground

import android.content.Context
import android.util.Log
import com.alone.security.RestrictedMode
import com.alone.security.RestrictedModeManager
import com.alone.security.SensitiveAppDetector
import java.util.concurrent.CopyOnWriteArrayList

data class ForegroundApp(
    val packageName: String,
    val timestamp: Long = System.currentTimeMillis()
)

interface ForegroundAppListener {
    fun onForegroundAppChanged(app: ForegroundApp)
    fun onSensitiveAppDetected(app: ForegroundApp)
    fun onSensitiveAppLeft(app: ForegroundApp)
}

/**
 * Tracks active foreground package transitions without inspecting or storing sensitive window content.
 */
class ForegroundAppMonitor private constructor(private val context: Context) {

    companion object {
        private const val TAG = "ForegroundAppMonitor"

        @Volatile
        private var instance: ForegroundAppMonitor? = null

        fun getInstance(context: Context): ForegroundAppMonitor {
            return instance ?: synchronized(this) {
                instance ?: ForegroundAppMonitor(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val sensitiveAppDetector = SensitiveAppDetector.getInstance(context)
    private val restrictedModeManager = RestrictedModeManager.getInstance(context)
    private val listeners = CopyOnWriteArrayList<ForegroundAppListener>()

    @Volatile
    var currentForegroundApp: ForegroundApp = ForegroundApp("")
        private set

    fun addListener(listener: ForegroundAppListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: ForegroundAppListener) {
        listeners.remove(listener)
    }

    /**
     * Called whenever a window state change reports a new package.
     */
    fun onAppTransition(newPackageName: String) {
        if (newPackageName.isBlank()) return
        val prevApp = currentForegroundApp
        if (prevApp.packageName == newPackageName) return

        val app = ForegroundApp(packageName = newPackageName)
        currentForegroundApp = app
        Log.i(TAG, "Foreground app transition: ${prevApp.packageName} -> ${app.packageName}")

        val wasSensitive = sensitiveAppDetector.isSensitive(prevApp.packageName)
        val isNowSensitive = sensitiveAppDetector.isSensitive(newPackageName)

        if (isNowSensitive) {
            restrictedModeManager.enterSensitiveMode(newPackageName)
            listeners.forEach { it.onSensitiveAppDetected(app) }
        } else if (wasSensitive) {
            restrictedModeManager.exitSensitiveMode()
            listeners.forEach { it.onSensitiveAppLeft(app) }
        }

        listeners.forEach { it.onForegroundAppChanged(app) }
    }
}
