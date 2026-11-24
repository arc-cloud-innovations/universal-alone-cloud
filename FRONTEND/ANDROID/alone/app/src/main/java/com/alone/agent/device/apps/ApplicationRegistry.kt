package com.alone.agent.device.apps

import android.content.Context
import android.util.Log
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.DataStatus
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * 15.3 Application Registry
 * Thread-safe registry providing cached, indexed access to discovered applications.
 * Can be refreshed on app-install/remove broadcasts (15.21).
 */
class ApplicationRegistry(private val context: Context) {

    companion object {
        private const val TAG = "ApplicationRegistry"
        @Volatile
        private var INSTANCE: ApplicationRegistry? = null

        fun getInstance(context: Context): ApplicationRegistry {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ApplicationRegistry(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val collector = ApplicationCollector(context)
    private val cachedResult = AtomicReference<DataResult<List<InstalledApplication>>?>(null)
    private val packageMap = ConcurrentHashMap<String, InstalledApplication>()

    init {
        refresh()
    }

    @Synchronized
    fun refresh(): DataResult<List<InstalledApplication>> {
        val result = collector.collect()
        cachedResult.set(result)

        packageMap.clear()
        result.data?.forEach { app ->
            packageMap[app.packageName] = app
        }
        Log.i(TAG, "ApplicationRegistry refreshed: ${packageMap.size} apps (Status: ${result.status})")
        return result
    }

    fun getDiscoveredResult(): DataResult<List<InstalledApplication>> {
        return cachedResult.get() ?: refresh()
    }

    fun getAllApps(): List<InstalledApplication> = packageMap.values.toList()

    fun getLaunchableApps(): List<InstalledApplication> =
        packageMap.values.filter { it.isLaunchable }

    fun getUserApps(): List<InstalledApplication> =
        packageMap.values.filter { it.category == ApplicationCategory.USER_APPLICATION }

    fun getSystemApps(): List<InstalledApplication> =
        packageMap.values.filter { it.category == ApplicationCategory.SYSTEM_APPLICATION }

    fun findByPackage(packageName: String): InstalledApplication? =
        packageMap[packageName]

    fun findByLabel(label: String): InstalledApplication? {
        val exact = packageMap.values.firstOrNull { it.label.equals(label, ignoreCase = true) }
        if (exact != null) return exact

        return packageMap.values.firstOrNull {
            it.label.contains(label, ignoreCase = true) ||
                    it.packageName.contains(label, ignoreCase = true)
        }
    }
}
