package com.alone.agent.device

import android.content.Context
import android.util.Log
import com.alone.agent.device.apps.ApplicationRegistry
import com.alone.agent.device.apps.InstalledApplication
import com.alone.agent.device.collectors.BatteryCollector
import com.alone.agent.device.collectors.DeviceInfoCollector
import com.alone.agent.device.collectors.HardwareFeatureCollector
import com.alone.agent.device.collectors.MemoryCollector
import com.alone.agent.device.collectors.SensorCollector
import com.alone.agent.device.collectors.StorageCollector
import com.alone.agent.device.model.BatteryInfo
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.DeviceInfo
import com.alone.agent.device.model.HardwareFeatureInfo
import com.alone.agent.device.model.MemoryInfoData
import com.alone.agent.device.model.SensorAvailabilityInfo
import com.alone.agent.device.model.StorageInfoData
import com.alone.agent.device.workspace.DeviceWorkspaceManager

/**
 * 15.1 & 15.12 Device Intelligence Agent
 * Primary boundary agent for Android hardware, battery, RAM, storage, sensors, and application inventory.
 * Strictly uses Android public APIs and isolates AI reasoning from raw device primitives.
 */
class DeviceIntelligenceAgent(private val context: Context) {

    companion object {
        private const val TAG = "DeviceIntelligenceAgent"
    }

    private val deviceInfoCollector = DeviceInfoCollector()
    private val batteryCollector = BatteryCollector(context)
    private val memoryCollector = MemoryCollector(context)
    private val storageCollector = StorageCollector()
    private val hardwareCollector = HardwareFeatureCollector(context)
    private val sensorCollector = SensorCollector(context)
    private val appRegistry = ApplicationRegistry.getInstance(context)
    private val workspaceManager = DeviceWorkspaceManager(context)

    // --- Direct Public Android API Collection (Dynamic / Fresh) ---

    fun getDeviceInfo(): DataResult<DeviceInfo> = deviceInfoCollector.collect()

    /**
     * 15.21 Always reads real-time dynamic value for battery inquiries.
     */
    fun getBatteryInfo(): DataResult<BatteryInfo> = batteryCollector.collect()

    fun getMemoryInfo(): DataResult<MemoryInfoData> = memoryCollector.collect()

    fun getStorageInfo(): DataResult<StorageInfoData> = storageCollector.collect()

    fun getHardwareFeatures(): DataResult<List<HardwareFeatureInfo>> = hardwareCollector.collectAll()

    fun checkHardwareFeature(featureName: String): HardwareFeatureInfo =
        hardwareCollector.checkFeature(featureName)

    fun getSensors(): DataResult<List<SensorAvailabilityInfo>> = sensorCollector.collectStandardSensors()

    fun getDiscoveredApplications(): DataResult<List<InstalledApplication>> =
        appRegistry.getDiscoveredResult()

    fun getSystemApplications(): List<InstalledApplication> =
        appRegistry.getSystemApps()

    fun getUserApplications(): List<InstalledApplication> =
        appRegistry.getUserApps()

    fun getLaunchableApplications(): List<InstalledApplication> =
        appRegistry.getLaunchableApps()

    fun refreshApplications(): DataResult<List<InstalledApplication>> =
        appRegistry.refresh()

    fun isAppInstalled(packageName: String): Boolean =
        appRegistry.findByPackage(packageName) != null

    fun findAppByName(name: String): InstalledApplication? =
        appRegistry.findByLabel(name)

    /**
     * 15.16 Persists structured metadata snapshots to private Device Workspace.
     */
    fun persistAllSnapshots(): Boolean {
        var allSuccess = true

        val devInfo = getDeviceInfo()
        if (devInfo.data != null) {
            allSuccess = allSuccess && workspaceManager.saveSnapshot("device_info.json", devInfo.data)
            allSuccess = allSuccess && workspaceManager.saveSnapshot("system_info.json", mapOf(
                "osRelease" to devInfo.data.osRelease,
                "sdkInt" to devInfo.data.sdkInt,
                "supportedAbis" to devInfo.data.supportedAbis
            ))
        }

        val hw = getHardwareFeatures()
        if (hw.data != null) {
            allSuccess = allSuccess && workspaceManager.saveSnapshot("hardware_features.json", hw.data)
        }

        val apps = getDiscoveredApplications()
        if (apps.data != null) {
            allSuccess = allSuccess && workspaceManager.saveSnapshot("applications.json", apps.data)
        }

        val battery = getBatteryInfo()
        if (battery.data != null) {
            allSuccess = allSuccess && workspaceManager.saveSnapshot("battery.json", battery.data)
        }

        val storage = getStorageInfo()
        if (storage.data != null) {
            allSuccess = allSuccess && workspaceManager.saveSnapshot("storage.json", storage.data)
        }

        val mem = getMemoryInfo()
        if (mem.data != null) {
            allSuccess = allSuccess && workspaceManager.saveSnapshot("memory.json", mem.data)
        }

        val statusMap = mapOf(
            "lastUpdate" to System.currentTimeMillis(),
            "deviceModel" to (devInfo.data?.model ?: "UNKNOWN"),
            "batteryPercentage" to battery.data?.percentage,
            "installedAppsCount" to (apps.data?.size ?: 0),
            "status" to "ACTIVE"
        )
        allSuccess = allSuccess && workspaceManager.saveSnapshot("status.json", statusMap)

        Log.i(TAG, "DeviceIntelligenceAgent snapshots persisted. Success: $allSuccess")
        return allSuccess
    }
}
