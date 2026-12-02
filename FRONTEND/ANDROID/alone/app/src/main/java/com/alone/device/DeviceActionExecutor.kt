package com.alone.device

import android.content.Context
import com.alone.device.accessibility.AccessibilityController
import com.alone.device.apps.AppController
import com.alone.device.connectivity.BluetoothController
import com.alone.device.connectivity.WifiController
import com.alone.device.display.BrightnessController
import com.alone.device.files.FileController
import com.alone.device.media.MediaController
import com.alone.device.media.VolumeController
import com.alone.device.system.SystemController

/**
 * Dispatches DeviceActions to appropriate specialized hardware/system controllers (Section 9).
 */
class DeviceActionExecutor(
    private val context: Context,
    val apps: AppController = AppController(context),
    val system: SystemController = SystemController(context),
    val accessibility: AccessibilityController = AccessibilityController(),
    val volume: VolumeController = VolumeController(context),
    val media: MediaController = MediaController(context),
    val wifi: WifiController = WifiController(context),
    val bluetooth: BluetoothController = BluetoothController(context),
    val brightness: BrightnessController = BrightnessController(context),
    val files: FileController = FileController(context)
) {

    fun execute(action: DeviceAction): DeviceObservation {
        return when (action.type) {
            DeviceActionType.OPEN_APP -> {
                val target = action.target ?: (action.arguments["app_name"] as? String) ?: ""
                apps.openApp(target)
            }

            DeviceActionType.CLOSE_APP -> {
                system.goHome()
            }

            DeviceActionType.CLICK -> {
                val target = action.target ?: (action.arguments["text"] as? String) ?: ""
                accessibility.click(target)
            }

            DeviceActionType.TYPE -> {
                val text = (action.arguments["text"] as? String) ?: action.target ?: ""
                val targetField = action.arguments["field"] as? String
                accessibility.type(text, targetField)
            }

            DeviceActionType.SCROLL -> {
                val down = (action.arguments["direction"] as? String) != "up"
                accessibility.scroll(down)
            }

            DeviceActionType.SWIPE -> {
                accessibility.scroll(true)
            }

            DeviceActionType.HOME -> {
                system.goHome()
            }

            DeviceActionType.BACK -> {
                system.goBack()
            }

            DeviceActionType.RECENTS -> {
                system.openRecents()
            }

            DeviceActionType.OPEN_SETTINGS -> {
                system.openSettings()
            }

            DeviceActionType.OPEN_NOTIFICATIONS -> {
                system.openNotifications()
            }

            DeviceActionType.SET_VOLUME -> {
                val dir = (action.arguments["direction"] as? Int) ?: 0
                val level = action.arguments["level"] as? Int
                if (level != null) {
                    volume.setVolume(level)
                } else {
                    volume.adjustVolume(if (dir >= 0) 1 else -1)
                }
            }

            DeviceActionType.SET_BRIGHTNESS -> {
                brightness.openDisplaySettings()
            }

            DeviceActionType.READ_SCREEN -> {
                val elements = accessibility.observeHierarchy()
                DeviceObservation(
                    success = true,
                    targetFound = elements.isNotEmpty(),
                    details = "Observed ${elements.size} elements on active screen."
                )
            }

            DeviceActionType.TOGGLE_SUPPORTED_SETTING -> {
                val setting = action.target?.lowercase() ?: ""
                when {
                    setting.contains("wifi") -> wifi.openWifiSettings()
                    setting.contains("bluetooth") -> bluetooth.openBluetoothSettings()
                    else -> system.openSettings()
                }
            }

            DeviceActionType.FILE_OPERATION -> {
                files.inspectStorage()
            }
        }
    }
}
