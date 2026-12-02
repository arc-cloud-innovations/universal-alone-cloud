package com.alone.agent.device.collectors

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.DataStatus
import com.alone.agent.device.model.HardwareFeatureInfo

/**
 * 15.4 Hardware Feature Boundary
 * Checks system features through PackageManager.hasSystemFeature(...).
 * Never infers hardware from device model name.
 */
class HardwareFeatureCollector(private val context: Context) {

    private val packageManager: PackageManager? = try { context.packageManager } catch (e: Exception) { null }

    /**
     * Checks availability of a specific named feature.
     */
    fun checkFeature(featureName: String): HardwareFeatureInfo {
        val pm = packageManager
        if (pm == null) {
            return HardwareFeatureInfo(
                feature = featureName,
                available = false,
                status = DataStatus.NOT_AVAILABLE
            )
        }

        val pmConstant = resolveFeatureConstant(featureName)
        return if (pmConstant == null) {
            HardwareFeatureInfo(
                feature = featureName,
                available = false,
                status = DataStatus.NOT_AVAILABLE
            )
        } else {
            val has = pm.hasSystemFeature(pmConstant)
            HardwareFeatureInfo(
                feature = featureName,
                available = has,
                status = DataStatus.SUCCESS
            )
        }
    }

    /**
     * Collects availability of all standard hardware features.
     */
    fun collectAll(): DataResult<List<HardwareFeatureInfo>> {
        val features = listOf(
            "camera" to PackageManager.FEATURE_CAMERA,
            "camera_front" to PackageManager.FEATURE_CAMERA_FRONT,
            "bluetooth" to PackageManager.FEATURE_BLUETOOTH,
            "wifi" to PackageManager.FEATURE_WIFI,
            "nfc" to PackageManager.FEATURE_NFC,
            "location_gps" to PackageManager.FEATURE_LOCATION_GPS,
            "microphone" to PackageManager.FEATURE_MICROPHONE,
            "telephony" to PackageManager.FEATURE_TELEPHONY,
            "sensor_accelerometer" to PackageManager.FEATURE_SENSOR_ACCELEROMETER,
            "sensor_gyroscope" to PackageManager.FEATURE_SENSOR_GYROSCOPE,
            "sensor_compass" to PackageManager.FEATURE_SENSOR_COMPASS,
            "fingerprint" to (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PackageManager.FEATURE_FINGERPRINT else null),
            "biometric" to (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "android.hardware.biometrics" else null),
            "usb_host" to PackageManager.FEATURE_USB_HOST,
            "usb_accessory" to PackageManager.FEATURE_USB_ACCESSORY
        )

        val list = features.map { (name, constant) ->
            if (constant == null) {
                HardwareFeatureInfo(
                    feature = name,
                    available = false,
                    status = DataStatus.NOT_AVAILABLE
                )
            } else {
                val available = try {
                    packageManager?.hasSystemFeature(constant) ?: false
                } catch (e: Exception) {
                    false
                }
                HardwareFeatureInfo(
                    feature = name,
                    available = available,
                    status = DataStatus.SUCCESS
                )
            }
        }
        return DataResult.success(list)
    }

    private fun resolveFeatureConstant(featureName: String): String? {
        return when (featureName.lowercase()) {
            "camera" -> PackageManager.FEATURE_CAMERA
            "camera_front", "front_camera" -> PackageManager.FEATURE_CAMERA_FRONT
            "bluetooth" -> PackageManager.FEATURE_BLUETOOTH
            "wifi", "wi-fi" -> PackageManager.FEATURE_WIFI
            "nfc" -> PackageManager.FEATURE_NFC
            "gps", "location", "location_gps" -> PackageManager.FEATURE_LOCATION_GPS
            "microphone", "mic" -> PackageManager.FEATURE_MICROPHONE
            "telephony", "cellular" -> PackageManager.FEATURE_TELEPHONY
            "accelerometer", "sensor_accelerometer" -> PackageManager.FEATURE_SENSOR_ACCELEROMETER
            "gyroscope", "sensor_gyroscope" -> PackageManager.FEATURE_SENSOR_GYROSCOPE
            "compass", "sensor_compass" -> PackageManager.FEATURE_SENSOR_COMPASS
            "fingerprint" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PackageManager.FEATURE_FINGERPRINT else null
            "biometric" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "android.hardware.biometrics" else null
            "usb_host" -> PackageManager.FEATURE_USB_HOST
            "usb_accessory" -> PackageManager.FEATURE_USB_ACCESSORY
            else -> featureName
        }
    }
}
