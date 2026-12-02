package com.alone.device.system

import android.content.Context
import com.alone.device.DeviceObservation

/**
 * Controller orchestrating system navigation, settings, and hardware observation (Section 9).
 */
class SystemController(private val context: Context) {

    val navigation: NavigationController = NavigationController(context)
    val stateReader: SystemStateReader = SystemStateReader(context)

    fun goHome(): DeviceObservation {
        val success = navigation.goHome()
        return DeviceObservation(success = success, details = if (success) "Navigated to home screen." else "Failed to navigate home.")
    }

    fun goBack(): DeviceObservation {
        val success = navigation.goBack()
        return DeviceObservation(success = success, details = if (success) "Navigated back." else "Accessibility service unavailable for back navigation.")
    }

    fun openRecents(): DeviceObservation {
        val success = navigation.openRecents()
        return DeviceObservation(success = success, details = if (success) "Opened recents screen." else "Accessibility service unavailable for recents.")
    }

    fun openNotifications(): DeviceObservation {
        val success = navigation.openNotifications()
        return DeviceObservation(success = success, details = if (success) "Opened notifications." else "Accessibility service unavailable for notifications.")
    }

    fun openSettings(): DeviceObservation {
        val success = navigation.openSettings()
        return DeviceObservation(success = success, details = if (success) "Opened system settings." else "Failed to open settings.")
    }

    fun getBatteryLevel(): Int = stateReader.getBatteryInfo().level
}
