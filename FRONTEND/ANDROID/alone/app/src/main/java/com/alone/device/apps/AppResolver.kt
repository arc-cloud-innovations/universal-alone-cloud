package com.alone.device.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build

data class AppInfo(
    val appName: String,
    val packageName: String,
    val isSystemApp: Boolean
)

/**
 * Resolves application names to Android package names and launch intents (Section 9, 15).
 */
class AppResolver(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    private val commonPackageMap = mapOf(
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "settings" to "com.android.settings",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "whatsapp" to "com.whatsapp",
        "camera" to "com.google.android.GoogleCamera",
        "gmail" to "com.google.android.gm",
        "play store" to "com.android.vending",
        "clock" to "com.google.android.deskclock",
        "calculator" to "com.google.android.calculator"
    )

    fun resolvePackage(target: String): String? {
        val cleanTarget = target.trim().lowercase()

        // 1. Check known aliases
        commonPackageMap[cleanTarget]?.let { pkg ->
            if (isPackageInstalled(pkg)) return pkg
        }

        // 2. Exact match against installed packages
        val installedApps = getInstalledApps()
        val exact = installedApps.find { it.appName.equals(cleanTarget, ignoreCase = true) }
        if (exact != null) return exact.packageName

        // 3. Substring match
        val partial = installedApps.find { it.appName.contains(cleanTarget, ignoreCase = true) }
        if (partial != null) return partial.packageName

        return null
    }

    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun getInstalledApps(): List<AppInfo> {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(mainIntent, 0)
        }

        return resolveInfos.mapNotNull { resolve ->
            val pkg = resolve.activityInfo?.packageName ?: return@mapNotNull null
            val label = resolve.loadLabel(packageManager)?.toString() ?: pkg
            val isSystem = (resolve.activityInfo.applicationInfo?.flags?.and(android.content.pm.ApplicationInfo.FLAG_SYSTEM)) != 0
            AppInfo(appName = label, packageName = pkg, isSystemApp = isSystem)
        }.distinctBy { it.packageName }
    }
}
