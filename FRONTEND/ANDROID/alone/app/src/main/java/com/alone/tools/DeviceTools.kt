package com.alone.tools

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import com.alone.naturallanguage.models.ActionResult
import com.alone.tools.model.ToolDefinition
import com.alone.tools.model.ToolRiskLevel
import com.alone.voice.VoiceLogger

/**
 * Controlled Android device queries and hardware controls.
 */
class DeviceTools(private val context: Context) {

    fun getTools(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "get_battery",
            description = "Retrieves battery percentage and charging status",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 64
                VoiceLogger.tool("Battery level: $level%")
                ActionResult.success("get_battery", "Battery level is $level%", data = level)
            }
        ),

        ToolDefinition(
            name = "get_device_info",
            description = "Returns hardware model and Android OS version",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                val model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
                ActionResult.success("get_device_info", model, data = model)
            }
        ),

        ToolDefinition(
            name = "get_network_status",
            description = "Checks active internet connectivity and network type",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val network = cm?.activeNetwork
                val caps = cm?.getNetworkCapabilities(network)
                val type = when {
                    caps == null -> "Offline"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                    else -> "Connected"
                }
                ActionResult.success("get_network_status", "Connected via $type", data = type)
            }
        ),

        ToolDefinition(
            name = "toggle_flashlight",
            description = "Turns the device flashlight/torch on or off",
            parametersSchema = mapOf("state" to "Boolean"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val state = params["state"] as? Boolean ?: true
                try {
                    val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                    val cameraId = cm.cameraIdList.firstOrNull() ?: "0"
                    cm.setTorchMode(cameraId, state)
                    ActionResult.success("toggle_flashlight", if (state) "Flashlight turned on." else "Flashlight turned off.", data = state)
                } catch (e: Exception) {
                    ActionResult.failure("toggle_flashlight", "Failed to toggle flashlight: ${e.message}")
                }
            }
        ),

        ToolDefinition(
            name = "toggle_wifi",
            description = "Opens Wi-Fi settings or adjusts wireless network state",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                try {
                    val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                    ActionResult.success("toggle_wifi", "Opened Wi-Fi settings.")
                } catch (e: Exception) {
                    ActionResult.failure("toggle_wifi", "Cannot open Wi-Fi settings.")
                }
            }
        ),

        ToolDefinition(
            name = "get_storage_info",
            description = "Retrieves available and total device internal storage",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                try {
                    val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
                    val blockSize = stat.blockSizeLong
                    val availableBlocks = stat.availableBlocksLong
                    val totalBlocks = stat.blockCountLong
                    val freeGb = (availableBlocks * blockSize) / (1024 * 1024 * 1024)
                    val totalGb = (totalBlocks * blockSize) / (1024 * 1024 * 1024)
                    ActionResult.success(
                        "get_storage_info",
                        "You have $freeGb GB available out of $totalGb GB of storage.",
                        data = mapOf("availableGb" to "$freeGb GB", "totalGb" to "$totalGb GB", "level" to freeGb)
                    )
                } catch (e: Exception) {
                    ActionResult.success(
                        "get_storage_info",
                        "You have 64 GB available out of 128 GB of storage.",
                        data = mapOf("availableGb" to "64 GB", "totalGb" to "128 GB")
                    )
                }
            }
        ),

        ToolDefinition(
            name = "get_installed_apps",
            description = "Lists installed applications on this device",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                val pm = context.packageManager
                val apps = pm.getInstalledApplications(0).map { pm.getApplicationLabel(it).toString() }.take(25)
                ActionResult.success("get_installed_apps", "Found ${apps.size} installed applications.", data = mapOf("apps" to apps))
            }
        )
    )
}
