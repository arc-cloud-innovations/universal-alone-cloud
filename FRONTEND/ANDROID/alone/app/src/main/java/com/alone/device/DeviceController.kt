package com.alone.device

import android.content.Context
import com.alone.device.accessibility.AccessibilityController
import com.alone.device.apps.AppController
import com.alone.device.connectivity.NetworkStateReader
import com.alone.device.connectivity.WifiController
import com.alone.device.media.VolumeController
import com.alone.device.system.SystemController
import kotlinx.coroutines.delay

/**
 * Master Device Execution Facade for ALONE Assistant (Sections 9, 31, 38, 54).
 * Stone decides what needs to happen; DeviceController executes and verifies it safely on Android.
 */
class DeviceController(
    private val context: Context,
    val permissionManager: DevicePermissionManager = DevicePermissionManager(context),
    val executor: DeviceActionExecutor = DeviceActionExecutor(context),
    val verifier: DeviceActionVerifier = DeviceActionVerifier(),
    val accessibility: AccessibilityController = executor.accessibility,
    val apps: AppController = executor.apps,
    val system: SystemController = executor.system,
    val volume: VolumeController = executor.volume,
    val network: NetworkStateReader = NetworkStateReader(context),
    val wifi: WifiController = executor.wifi
) {

    /**
     * Executes an approved DeviceAction through the safe execution & verification loop (Section 31).
     * ACTION -> WAIT FOR STATE CHANGE -> OBSERVE -> COMPARE EXPECTED STATE -> VERIFY
     */
    suspend fun executeAction(action: DeviceAction): DeviceObservation {
        // 1. Check authorization and risk boundary
        if (!permissionManager.isActionAuthorized(action)) {
            return DeviceObservation(
                success = false,
                details = "Action '${action.type}' is not authorized or requires user confirmation."
            )
        }

        // 2. Execute Action
        val rawObservation = executor.execute(action)

        // 3. Wait for UI state transition
        delay(250)

        // 4. Observe Post-Action State
        val currentPackage = accessibility.monitor.getCurrentPackage()
        val currentActivity = accessibility.monitor.getCurrentActivity()

        val observed = rawObservation.copy(
            currentPackage = if (currentPackage.isNotBlank()) currentPackage else rawObservation.currentPackage,
            currentActivity = currentActivity
        )

        // 5. Verification
        val isVerified = verifier.verify(action, observed)
        return observed.copy(success = isVerified)
    }

    /**
     * Returns semantic elements from current screen via Accessibility Tree (Section 11).
     */
    fun observeScreen(): List<AloneUIElement> {
        return accessibility.observeHierarchy()
    }

    /**
     * Returns a snapshot of relevant device state (Section 38).
     */
    fun getDeviceState(): DeviceState {
        val batteryInfo = system.stateReader.getBatteryInfo()
        val netState = network.getNetworkState()
        val vol = volume.getVolume()
        val maxVol = volume.getMaxVolume()
        val a11yActive = accessibility.isServiceActive()
        val currentPkg = accessibility.monitor.getCurrentPackage()

        return DeviceState(
            packageName = currentPkg.ifBlank { null },
            batteryLevel = batteryInfo.level,
            isCharging = batteryInfo.isCharging,
            wifiConnected = netState.isWifi && netState.isConnected,
            volumeLevel = vol,
            maxVolume = maxVol,
            accessibilityActive = a11yActive
        )
    }
}
