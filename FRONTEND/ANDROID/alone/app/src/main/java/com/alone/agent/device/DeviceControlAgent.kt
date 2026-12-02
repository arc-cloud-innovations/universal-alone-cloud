package com.alone.agent.device

import android.content.Context
import android.util.Log
import com.alone.actions.ActionResult
import com.alone.brain.StructuredIntent
import com.alone.security.AuditLogger

/**
 * Dedicated Device Control Agent for ALONE.
 * Bridges ALONE Brain / Task Planner with physical Android hardware, connectivity,
 * display, audio, settings, and navigation tools.
 */
class DeviceControlAgent(private val context: Context) {

    companion object {
        private const val TAG = "DeviceControlAgent"
    }

    val registry = DeviceToolRegistry(context)

    /**
     * Executes a structured device tool action.
     */
    fun executeTool(
        toolName: String,
        action: String,
        parameters: Map<String, Any> = emptyMap()
    ): DeviceToolResult {
        Log.i(TAG, "DeviceControlAgent executing: $toolName -> $action (params: $parameters)")
        AuditLogger.log("DEVICE_TOOL_START", "Tool: $toolName, Action: $action")

        val tool = registry.getTool(toolName)
        if (tool == null) {
            Log.w(TAG, "Tool $toolName not found in registry.")
            return DeviceToolResult(
                toolName = toolName,
                action = action,
                success = false,
                verified = false,
                message = "Device tool '$toolName' is not supported."
            )
        }

        if (!tool.isSupported()) {
            Log.w(TAG, "Tool $toolName is not supported on this hardware.")
            return DeviceToolResult(
                toolName = toolName,
                action = action,
                success = false,
                verified = true,
                message = "This device does not support ${tool.name}."
            )
        }

        // Security / Risk check
        if (tool.riskLevel == RiskLevel.HIGH) {
            val confirmed = parameters["confirmed"] as? Boolean ?: false
            if (!confirmed) {
                return DeviceToolResult(
                    toolName = toolName,
                    action = action,
                    success = false,
                    verified = false,
                    message = "This action requires your confirmation. Would you like to proceed?"
                )
            }
        }

        // Execute
        val result = try {
            tool.execute(action, parameters)
        } catch (e: Exception) {
            Log.e(TAG, "Exception executing $toolName: ${e.message}", e)
            DeviceToolResult(
                toolName = toolName,
                action = action,
                success = false,
                verified = false,
                message = "Error executing $toolName: ${e.message}"
            )
        }

        AuditLogger.log(
            if (result.success) "DEVICE_TOOL_SUCCESS" else "DEVICE_TOOL_FAILED",
            "Tool: $toolName, Verified: ${result.verified}, Message: ${result.message}"
        )
        return result
    }

    /**
     * Translates a StructuredIntent into device tool execution and returns an ActionResult.
     */
    fun handleIntent(intent: StructuredIntent): ActionResult {
        val toolName = intent.target ?: "SettingsTool"
        val action = (intent.parameters["action"] as? String) ?: "QUERY"
        val params = intent.parameters

        val result = executeTool(toolName, action, params)

        return ActionResult(
            success = result.success,
            action = "DEVICE_CONTROL",
            message = result.message
        )
    }

    /**
     * 15.13 & 15.14 Executes a strictly validated, typed DeviceAction.
     * Never executes shell, root, or arbitrary code.
     */
    fun executeDeviceAction(action: com.alone.agent.device.control.DeviceAction): DeviceToolResult {
        return when (action) {
            is com.alone.agent.device.control.DeviceAction.LaunchApplication -> {
                launchApplication(action.packageName)
            }
            is com.alone.agent.device.control.DeviceAction.OpenSettings -> {
                executeTool("SettingsTool", "QUERY")
            }
            is com.alone.agent.device.control.DeviceAction.OpenWifiSettings -> {
                openSystemSettings(android.provider.Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings")
            }
            is com.alone.agent.device.control.DeviceAction.OpenBluetoothSettings -> {
                openSystemSettings(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings")
            }
            is com.alone.agent.device.control.DeviceAction.OpenBatterySettings -> {
                openSystemSettings(android.content.Intent.ACTION_POWER_USAGE_SUMMARY, "Battery Settings")
            }
            is com.alone.agent.device.control.DeviceAction.OpenAccessibilitySettings -> {
                openSystemSettings(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS, "Accessibility Settings")
            }
            is com.alone.agent.device.control.DeviceAction.OpenSoundSettings -> {
                openSystemSettings(android.provider.Settings.ACTION_SOUND_SETTINGS, "Sound Settings")
            }
            is com.alone.agent.device.control.DeviceAction.OpenDisplaySettings -> {
                openSystemSettings(android.provider.Settings.ACTION_DISPLAY_SETTINGS, "Display Settings")
            }
            is com.alone.agent.device.control.DeviceAction.SetFlashlight -> {
                executeTool("FlashlightTool", if (action.enabled) "ON" else "OFF")
            }
            is com.alone.agent.device.control.DeviceAction.QueryBattery -> {
                executeTool("BatteryInfoTool", "QUERY")
            }
            is com.alone.agent.device.control.DeviceAction.QueryStorage -> {
                executeTool("StorageInfoTool", "QUERY")
            }
            is com.alone.agent.device.control.DeviceAction.QueryMemory -> {
                executeTool("DeviceInfoTool", "RAM")
            }
            is com.alone.agent.device.control.DeviceAction.QueryDevice -> {
                executeTool("DeviceInfoTool", "QUERY")
            }
        }
    }

    /**
     * 15.13 Launch Application Boundary
     * Strictly uses PackageManager.getLaunchIntentForPackage and context.startActivity.
     * Never uses shell, root, or reflection.
     * Returns FAILURE with descriptive message if the application cannot be launched.
     */
    fun launchApplication(packageName: String): DeviceToolResult {
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent == null) {
                Log.w(TAG, "Cannot launch $packageName: No launch intent found.")
                return DeviceToolResult(
                    toolName = "AppLauncherTool",
                    action = "LAUNCH",
                    success = false,
                    verified = true,
                    message = "Could not launch application: '$packageName' is not installed or has no launcher activity."
                )
            }
            launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            Log.i(TAG, "Successfully started activity for package: $packageName")
            DeviceToolResult(
                toolName = "AppLauncherTool",
                action = "LAUNCH",
                success = true,
                verified = true,
                message = "Launched application: $packageName"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch $packageName: ${e.message}", e)
            DeviceToolResult(
                toolName = "AppLauncherTool",
                action = "LAUNCH",
                success = false,
                verified = false,
                message = "Failed to launch application $packageName: ${e.message}"
            )
        }
    }

    private fun openSystemSettings(action: String, displayName: String): DeviceToolResult {
        return try {
            val intent = android.content.Intent(action).apply {
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            DeviceToolResult(
                toolName = "SettingsTool",
                action = action,
                success = true,
                verified = true,
                message = "Opened $displayName."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error opening $displayName: ${e.message}")
            DeviceToolResult(
                toolName = "SettingsTool",
                action = action,
                success = false,
                verified = false,
                message = "Could not open $displayName: ${e.message}"
            )
        }
    }
}

