package com.alone.agent.device.tools

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import com.alone.agent.device.DeviceTool
import com.alone.agent.device.DeviceToolResult
import com.alone.agent.device.RiskLevel
import java.util.Locale

/**
 * Do Not Disturb (DND) / Notification policy control and query.
 */
class DoNotDisturbTool(private val context: Context) : DeviceTool {
    override val name: String = "DoNotDisturbTool"
    override val category: String = "System"
    override val riskLevel: RiskLevel = RiskLevel.MEDIUM

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    override fun isSupported(): Boolean = notificationManager != null

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val nm = notificationManager ?: return DeviceToolResult(
            toolName = name,
            action = action,
            success = false,
            verified = false,
            message = "Notification manager unavailable."
        )

        val isGranted = nm.isNotificationPolicyAccessGranted

        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                val isDndOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isDndOn) "Do Not Disturb is enabled." else "Do Not Disturb is off.",
                    data = mapOf("enabled" to isDndOn)
                )
            }

            "TURN_ON", "ON" -> {
                if (isGranted) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Do Not Disturb turned on."
                    )
                } else {
                    openPolicySettings()
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = false,
                        message = "I need notification-policy access before I can control Do Not Disturb. I've opened the settings for you.",
                        fallback = "OPEN_POLICY_SETTINGS"
                    )
                }
            }

            "TURN_OFF", "OFF" -> {
                if (isGranted) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Do Not Disturb turned off."
                    )
                } else {
                    openPolicySettings()
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = false,
                        message = "I need notification-policy access before I can control Do Not Disturb. I've opened the settings for you.",
                        fallback = "OPEN_POLICY_SETTINGS"
                    )
                }
            }

            else -> {
                openPolicySettings()
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Opened Do Not Disturb access settings."
                )
            }
        }
    }

    private fun openPolicySettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}

/**
 * Battery Saver query and settings navigation.
 */
class BatterySaverTool(private val context: Context) : DeviceTool {
    override val name: String = "BatterySaverTool"
    override val category: String = "System"
    override val riskLevel: RiskLevel = RiskLevel.MEDIUM

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                val isSaverOn = powerManager?.isPowerSaveMode ?: false
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isSaverOn) "Battery saver is active." else "Battery saver is off.",
                    data = mapOf("enabled" to isSaverOn)
                )
            }

            else -> {
                val intent = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val opened = try {
                    context.startActivity(intent)
                    true
                } catch (e: Exception) {
                    try {
                        context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        })
                        true
                    } catch (e2: Exception) {
                        false
                    }
                }
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = opened,
                    verified = opened,
                    message = "Opened battery saver settings."
                )
            }
        }
    }
}

/**
 * Battery status, percentage, and charging information.
 */
class BatteryInfoTool(private val context: Context) : DeviceTool {
    override val name: String = "BatteryInfoTool"
    override val category: String = "Device Information"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else -1

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val chargingText = if (isCharging) " and currently charging" else ""
        val message = if (percent >= 0) {
            "Your battery is at $percent%$chargingText."
        } else {
            "Unable to read battery level."
        }

        return DeviceToolResult(
            toolName = name,
            action = action,
            success = percent >= 0,
            verified = true,
            message = message,
            data = mapOf("percent" to percent, "charging" to isCharging)
        )
    }
}

/**
 * Internal and available storage query.
 */
class StorageInfoTool(private val context: Context) : DeviceTool {
    override val name: String = "StorageInfoTool"
    override val category: String = "Device Information"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        return try {
            val path = Environment.getDataDirectory()
            val stat = StatFs(path.path)
            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val availableBlocks = stat.availableBlocksLong

            val totalBytes = totalBlocks * blockSize
            val availableBytes = availableBlocks * blockSize

            val totalGB = String.format(Locale.US, "%.1f", totalBytes / (1024.0 * 1024.0 * 1024.0))
            val availableGB = String.format(Locale.US, "%.1f", availableBytes / (1024.0 * 1024.0 * 1024.0))

            DeviceToolResult(
                toolName = name,
                action = action,
                success = true,
                verified = true,
                message = "You have ${availableGB} GB available out of ${totalGB} GB total storage.",
                data = mapOf("totalGB" to totalGB, "availableGB" to availableGB)
            )
        } catch (e: Exception) {
            DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = false,
                message = "Could not calculate storage information: ${e.message}"
            )
        }
    }
}

/**
 * Comprehensive device, OS, and RAM information.
 */
class DeviceInfoTool(private val context: Context) : DeviceTool {
    override val name: String = "DeviceInfoTool"
    override val category: String = "Device Information"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        val androidVersion = Build.VERSION.RELEASE
        val sdkLevel = Build.VERSION.SDK_INT

        // Memory info
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager?.getMemoryInfo(memInfo)
        val availMemGB = String.format(Locale.US, "%.1f", memInfo.availMem / (1024.0 * 1024.0 * 1024.0))
        val totalMemGB = String.format(Locale.US, "%.1f", memInfo.totalMem / (1024.0 * 1024.0 * 1024.0))

        val message = when (action.uppercase()) {
            "RAM" -> "Available RAM: ${availMemGB} GB out of ${totalMemGB} GB total."
            "ANDROID_VERSION" -> "Running Android $androidVersion (API level $sdkLevel)."
            else -> "You are using a $manufacturer $model running Android $androidVersion with ${availMemGB} GB free RAM."
        }

        return DeviceToolResult(
            toolName = name,
            action = action,
            success = true,
            verified = true,
            message = message,
            data = mapOf(
                "manufacturer" to manufacturer,
                "model" to model,
                "androidVersion" to androidVersion,
                "sdk" to sdkLevel,
                "availableRamGB" to availMemGB,
                "totalRamGB" to totalMemGB
            )
        )
    }
}

/**
 * Universal system settings navigation.
 */
class SettingsTool(private val context: Context) : DeviceTool {
    override val name: String = "SettingsTool"
    override val category: String = "System"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val target = (parameters["target"] as? String)?.lowercase() ?: action.lowercase()

        val intentAction = when {
            target.contains("sound") || target.contains("volume") || target.contains("audio") -> Settings.ACTION_SOUND_SETTINGS
            target.contains("display") || target.contains("screen") -> Settings.ACTION_DISPLAY_SETTINGS
            target.contains("app") || target.contains("applications") -> Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS
            target.contains("battery") || target.contains("power") -> Intent.ACTION_POWER_USAGE_SUMMARY
            target.contains("storage") -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            target.contains("date") || target.contains("time") -> Settings.ACTION_DATE_SETTINGS
            target.contains("accessibility") -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            target.contains("security") -> Settings.ACTION_SECURITY_SETTINGS
            target.contains("developer") -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            target.contains("notification") -> Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }

        val intent = Intent(intentAction).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val opened = try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
                true
            } catch (e2: Exception) {
                false
            }
        }

        return DeviceToolResult(
            toolName = name,
            action = action,
            success = opened,
            verified = opened,
            message = if (opened) "Opened Settings." else "Could not open Settings."
        )
    }
}
