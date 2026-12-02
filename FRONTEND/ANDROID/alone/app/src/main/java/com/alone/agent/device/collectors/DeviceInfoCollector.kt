package com.alone.agent.device.collectors

import android.os.Build
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.DeviceInfo

/**
 * 15.2 Android API Boundary - Device Information
 * Uses exclusively android.os.Build and android.os.Build.VERSION.
 * Strictly adheres to privacy boundaries: no IMEI, IMSI, SIM or private hardware IDs.
 */
class DeviceInfoCollector {

    fun collect(): DataResult<DeviceInfo> {
        return try {
            val supportedAbis = Build.SUPPORTED_ABIS?.toList() ?: emptyList()
            val info = DeviceInfo(
                manufacturer = Build.MANUFACTURER ?: "UNKNOWN",
                brand = Build.BRAND ?: "UNKNOWN",
                model = Build.MODEL ?: "UNKNOWN",
                device = Build.DEVICE ?: "UNKNOWN",
                product = Build.PRODUCT ?: "UNKNOWN",
                hardware = Build.HARDWARE ?: "UNKNOWN",
                osRelease = Build.VERSION.RELEASE ?: "UNKNOWN",
                sdkInt = Build.VERSION.SDK_INT,
                supportedAbis = supportedAbis
            )
            DataResult.success(info)
        } catch (e: Exception) {
            DataResult.failed("Error reading Build information: ${e.message}")
        }
    }
}
