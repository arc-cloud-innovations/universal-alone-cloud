package com.alone.agent.device.apps

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.DataStatus

/**
 * 15.3 Application Discovery Boundary
 * Uses PackageManager public APIs to discover applications.
 * Accurately categorizes VISIBLE vs LAUNCHABLE and SYSTEM vs USER.
 * Respects Android package visibility constraints and sets status = LIMITED if restricted.
 */
class ApplicationCollector(private val context: Context) {

    private val packageManager: PackageManager? = try { context.packageManager } catch (e: Exception) { null }

    /**
     * Collects all discoverable applications subject to Android package visibility rules.
     */
    fun collect(): DataResult<List<InstalledApplication>> {
        val pm = packageManager ?: return DataResult.notAvailable("PackageManager is not available in current context.")

        return try {
            val packages: List<PackageInfo> = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
                } else {
                    pm.getInstalledPackages(0)
                }
            } catch (e: Exception) {
                emptyList()
            }

            val appList = mutableListOf<InstalledApplication>()

            for (pkg in packages) {
                val appInfo = pkg.applicationInfo ?: continue
                val pkgName = pkg.packageName

                val label = try {
                    pm.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    pkgName
                }

                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                        (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

                val launchIntent = try {
                    pm.getLaunchIntentForPackage(pkgName)
                } catch (e: Exception) {
                    null
                }

                val isLaunchable = launchIntent != null
                val visibility = if (isLaunchable) {
                    ApplicationVisibility.LAUNCHABLE_APPLICATION
                } else {
                    ApplicationVisibility.VISIBLE_APPLICATION
                }

                val category = if (isSystem) {
                    ApplicationCategory.SYSTEM_APPLICATION
                } else {
                    ApplicationCategory.USER_APPLICATION
                }

                val versionCode = PackageInfoCompat.getLongVersionCode(pkg)

                appList.add(
                    InstalledApplication(
                        packageName = pkgName,
                        label = label,
                        category = category,
                        visibility = visibility,
                        isLaunchable = isLaunchable,
                        versionName = pkg.versionName,
                        versionCode = versionCode,
                        installedTimeMs = pkg.firstInstallTime,
                        updatedTimeMs = pkg.lastUpdateTime
                    )
                )
            }

            // Check if package visibility might be restricted by Android 11+ rules
            val isRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    appList.size < 15 // Typical default apps with no queries in Android 11+

            if (isRestricted) {
                DataResult.limited(
                    data = appList,
                    reason = "Android package visibility limits application discovery."
                )
            } else {
                DataResult.success(appList)
            }
        } catch (e: Exception) {
            DataResult.failed("Application discovery failed: ${e.message}")
        }
    }
}
