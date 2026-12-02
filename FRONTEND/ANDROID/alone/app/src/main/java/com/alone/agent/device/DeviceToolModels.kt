package com.alone.agent.device

/**
 * Risk classification for system operations.
 * - LOW: Read-only info, media adjustments, flashlight, app opens.
 * - MEDIUM: Connectivity changes, Do Not Disturb, rotation, system preferences.
 * - HIGH: Security modifications, destructive actions (requires explicit user confirmation).
 */
enum class RiskLevel {
    LOW,
    MEDIUM,
    HIGH
}

/**
 * Device Action Policy layer assessing risk levels for safety and confirmation requirements.
 */
object ActionRiskPolicy {
    fun evaluateRisk(toolName: String, action: String = ""): RiskLevel {
        return when (toolName) {
            "BatteryInfoTool", "StorageInfoTool", "DeviceInfoTool",
            "FlashlightTool", "BrightnessTool", "VolumeTool",
            "MediaPlaybackTool", "SettingsTool", "AppLauncherTool",
            "ScreenshotTool", "VibrationTool" -> RiskLevel.LOW

            "WiFiTool", "BluetoothTool", "HotspotTool", "AirplaneModeTool",
            "MobileNetworkTool", "NFCTool", "LocationTool", "RotationTool",
            "DoNotDisturbTool", "BatterySaverTool", "GlobalNavigationTool" -> RiskLevel.MEDIUM

            "SecuritySettingsTool", "DeviceAdminTool" -> RiskLevel.HIGH
            else -> RiskLevel.LOW
        }
    }
}

/**
 * Structured result returned by every Device Tool.
 */
data class DeviceToolResult(
    val toolName: String,
    val action: String,
    val success: Boolean,
    val verified: Boolean,
    val message: String,
    val data: Map<String, Any> = emptyMap(),
    val fallback: String? = null
)

/**
 * Unified interface implemented by all Android Device Tools.
 */
interface DeviceTool {
    val name: String
    val category: String
    val riskLevel: RiskLevel

    fun isSupported(): Boolean
    fun execute(action: String, parameters: Map<String, Any> = emptyMap()): DeviceToolResult
}
