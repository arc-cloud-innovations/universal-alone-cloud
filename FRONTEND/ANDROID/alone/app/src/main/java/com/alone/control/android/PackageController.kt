package com.alone.control.android

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log

class PackageController(private val context: Context) {

    fun isAppInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            Log.w("PackageController", "Package $packageName is not installed on this device.")
            false
        } catch (e: Exception) {
            Log.e("PackageController", "Error checking package $packageName", e)
            false
        }
    }

    fun isAppEnabled(packageName: String): Boolean {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            appInfo.enabled
        } catch (e: Exception) {
            false
        }
    }

    fun getAppName(packageName: String): String? {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            null
        }
    }
}
