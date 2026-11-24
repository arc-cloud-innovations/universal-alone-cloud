package com.alone.agent.device.model

/**
 * 15.2 Device information boundary.
 * Collected strictly from android.os.Build and android.os.Build.VERSION.
 * Never includes IMEI, IMSI, SIM secrets, device auth tokens, or private identifiers.
 */
data class DeviceInfo(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val product: String,
    val hardware: String,
    val osRelease: String,
    val sdkInt: Int,
    val supportedAbis: List<String>
)

/**
 * 15.6 Battery boundary.
 * Never converts missing values (e.g. temperature) into 0.
 */
data class BatteryInfo(
    val percentage: Int?,
    val isCharging: Boolean,
    val status: String,
    val powerSource: String,
    val health: String,
    val temperature: Double?,
    val voltage: Int?,
    val currentNowMicroamperes: Int?
)

/**
 * 15.7 RAM boundary.
 * Strictly uses ActivityManager.MemoryInfo. Does not claim per-process info.
 */
data class MemoryInfoData(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val usedRamBytes: Long,
    val isLowMemory: Boolean,
    val thresholdBytes: Long
)

/**
 * 15.8 Storage boundary.
 * Strictly uses StatFs for internal filesystem statistics.
 */
data class StorageInfoData(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long
)

/**
 * 15.4 Hardware feature boundary.
 * Uses PackageManager.hasSystemFeature(...). Never infers from model name.
 */
data class HardwareFeatureInfo(
    val feature: String,
    val available: Boolean,
    val status: DataStatus = DataStatus.SUCCESS
)

/**
 * 15.5 Sensor boundary.
 * Detects presence via SensorManager.getDefaultSensor(...).
 */
data class SensorAvailabilityInfo(
    val name: String,
    val type: Int,
    val available: Boolean,
    val vendor: String? = null,
    val maximumRange: Float? = null
)
