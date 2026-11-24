package com.alone.agent.device

import android.content.Context
import com.alone.agent.device.tools.*

/**
 * Centralized registry of all supported Android Device Tools.
 */
class DeviceToolRegistry(private val context: Context) {

    private val toolsByName = mutableMapOf<String, DeviceTool>()
    private val toolsByCategory = mutableMapOf<String, MutableList<DeviceTool>>()

    init {
        registerDefaultTools()
    }

    private fun registerDefaultTools() {
        // Connectivity
        register(WiFiTool(context))
        register(BluetoothTool(context))
        register(HotspotTool(context))
        register(AirplaneModeTool(context))
        register(MobileNetworkTool(context))
        register(NFCTool(context))
        register(LocationTool(context))

        // Hardware
        register(FlashlightTool(context))
        register(VolumeTool(context))
        register(BrightnessTool(context))
        register(RotationTool(context))
        register(VibrationTool(context))

        // System
        register(DoNotDisturbTool(context))
        register(BatterySaverTool(context))
        register(SettingsTool(context))

        // Device Information
        register(BatteryInfoTool(context))
        register(StorageInfoTool(context))
        register(DeviceInfoTool(context))

        // Media
        register(MediaPlaybackTool(context))

        // Actions & Navigation
        register(GlobalNavigationTool(context))
        register(ScreenshotTool(context))
        register(AppLauncherTool(context))
    }

    fun register(tool: DeviceTool) {
        toolsByName[tool.name.lowercase()] = tool
        toolsByCategory.getOrPut(tool.category) { mutableListOf() }.add(tool)
    }

    fun getTool(name: String): DeviceTool? {
        return toolsByName[name.lowercase()]
    }

    fun getToolsByCategory(category: String): List<DeviceTool> {
        return toolsByCategory[category] ?: emptyList()
    }

    fun listAllTools(): List<DeviceTool> {
        return toolsByName.values.toList()
    }

    fun listSupportedTools(): List<DeviceTool> {
        return toolsByName.values.filter { it.isSupported() }
    }
}
