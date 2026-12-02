package com.alone.device.apps

import android.content.Context
import com.alone.device.DeviceObservation

/**
 * Controller orchestrating app resolution, launch, and package inspection (Section 9).
 */
class AppController(private val context: Context) {

    val resolver: AppResolver = AppResolver(context)
    val launcher: AppLauncher = AppLauncher(context)

    fun openApp(target: String): DeviceObservation {
        val resolvedPackage = resolver.resolvePackage(target)
        if (resolvedPackage == null) {
            return DeviceObservation(
                success = false,
                targetFound = false,
                details = "Application '$target' is not installed or could not be found."
            )
        }

        val launched = launcher.launchPackage(resolvedPackage)
        return DeviceObservation(
            success = launched,
            currentPackage = resolvedPackage,
            targetFound = true,
            details = if (launched) "Application '$target' ($resolvedPackage) launched." else "Failed to launch '$target'."
        )
    }

    fun listApps(onlyUserApps: Boolean = false): List<AppInfo> {
        val all = resolver.getInstalledApps()
        return if (onlyUserApps) all.filter { !it.isSystemApp } else all
    }
}
