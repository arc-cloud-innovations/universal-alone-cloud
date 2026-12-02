package com.alone.security

import android.content.Context
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Manages Restricted Mode transitions when sensitive applications are active.
 */
class RestrictedModeManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "RestrictedModeMgr"

        @Volatile
        private var instance: RestrictedModeManager? = null

        fun getInstance(context: Context): RestrictedModeManager {
            return instance ?: synchronized(this) {
                instance ?: RestrictedModeManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    @Volatile
    var currentMode: RestrictedMode = RestrictedMode.NORMAL
        private set

    @Volatile
    var activeSensitivePackage: String? = null
        private set

    private val listeners = CopyOnWriteArrayList<(newMode: RestrictedMode, pkg: String?) -> Unit>()

    fun addListener(listener: (newMode: RestrictedMode, pkg: String?) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (newMode: RestrictedMode, pkg: String?) -> Unit) {
        listeners.remove(listener)
    }

    fun enterSensitiveMode(packageName: String) {
        if (currentMode == RestrictedMode.SENSITIVE_APP && activeSensitivePackage == packageName) return
        currentMode = RestrictedMode.SENSITIVE_APP
        activeSensitivePackage = packageName
        Log.w(TAG, "Entered RESTRICTED MODE (SENSITIVE_APP): $packageName")
        notifyListeners(RestrictedMode.SENSITIVE_APP, packageName)
    }

    fun exitSensitiveMode() {
        if (currentMode == RestrictedMode.NORMAL && activeSensitivePackage == null) return
        val prevPkg = activeSensitivePackage
        currentMode = RestrictedMode.NORMAL
        activeSensitivePackage = null
        Log.i(TAG, "Exited RESTRICTED MODE. Returned to NORMAL (was: $prevPkg)")
        notifyListeners(RestrictedMode.NORMAL, null)
    }

    fun isAutomationAllowed(): Boolean {
        return currentMode == RestrictedMode.NORMAL
    }

    fun isScreenReadingAllowed(): Boolean {
        return currentMode == RestrictedMode.NORMAL
    }

    private fun notifyListeners(mode: RestrictedMode, pkg: String?) {
        for (l in listeners) {
            try {
                l(mode, pkg)
            } catch (e: Exception) {
                Log.w(TAG, "Error in mode listener: ${e.message}")
            }
        }
    }
}
