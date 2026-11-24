package com.alone.agent.device.control

/**
 * 15.14 Controlled command interface for device actions.
 * Prevents arbitrary shell, code execution, or unvalidated parameters.
 */
sealed class DeviceAction {
    data object OpenSettings : DeviceAction()
    data object OpenWifiSettings : DeviceAction()
    data object OpenBluetoothSettings : DeviceAction()
    data object OpenBatterySettings : DeviceAction()
    data object OpenAccessibilitySettings : DeviceAction()
    data object OpenSoundSettings : DeviceAction()
    data object OpenDisplaySettings : DeviceAction()
    data class LaunchApplication(val packageName: String) : DeviceAction()
    data class SetFlashlight(val enabled: Boolean) : DeviceAction()
    data object QueryBattery : DeviceAction()
    data object QueryStorage : DeviceAction()
    data object QueryMemory : DeviceAction()
    data object QueryDevice : DeviceAction()
}
