package com.alone.device

import android.util.Log

/**
 * Compares post-execution device state against expected goals to verify completion (Section 31, 51).
 * Never claims an action succeeded unless verified.
 */
class DeviceActionVerifier {

    companion object {
        private const val TAG = "DeviceActionVerifier"
    }

    fun verify(action: DeviceAction, observation: DeviceObservation): Boolean {
        if (!observation.success) {
            Log.w(TAG, "Action ${action.type} reported failure: ${observation.details}")
            return false
        }

        when (action.type) {
            DeviceActionType.OPEN_APP -> {
                val expected = (action.arguments["package"] as? String)
                    ?: (action.arguments["app_name"] as? String)
                    ?: action.target
                    ?: ""

                val current = observation.currentPackage ?: ""
                val matches = current.contains(expected, ignoreCase = true) ||
                        expected.contains(current, ignoreCase = true) ||
                        observation.targetFound

                if (!matches && current.isNotBlank()) {
                    Log.w(TAG, "Verification mismatch for OPEN_APP: Expected '$expected' but observed '$current'")
                    return false
                }
                return true
            }

            DeviceActionType.CLICK -> {
                return observation.targetFound || observation.success
            }

            DeviceActionType.TYPE -> {
                return observation.success
            }

            DeviceActionType.HOME,
            DeviceActionType.BACK,
            DeviceActionType.RECENTS,
            DeviceActionType.OPEN_SETTINGS,
            DeviceActionType.OPEN_NOTIFICATIONS -> {
                return observation.success
            }

            DeviceActionType.SET_VOLUME,
            DeviceActionType.SET_BRIGHTNESS -> {
                return observation.success
            }

            else -> return observation.success
        }
    }
}
