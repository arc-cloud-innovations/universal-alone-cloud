package com.alone.actions

import android.content.Context
import android.hardware.camera2.CameraManager
import android.util.Log

class FlashlightAction(private val context: Context) {

    companion object {
        private const val TAG = "FlashlightAction"
    }

    fun execute(enable: Boolean): ActionResult {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            val cameraId = cameraManager?.cameraIdList?.firstOrNull()
            if (cameraManager != null && cameraId != null) {
                cameraManager.setTorchMode(cameraId, enable)
                val status = if (enable) "turned on" else "turned off"
                Log.i(TAG, "Flashlight $status.")
                ActionResult(
                    success = true,
                    action = "FLASHLIGHT_CONTROL",
                    message = "Flashlight is $status."
                )
            } else {
                ActionResult(
                    success = false,
                    action = "FLASHLIGHT_CONTROL",
                    message = "Flashlight is not available on this device."
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to toggle flashlight: ${e.message}")
            ActionResult(
                success = false,
                action = "FLASHLIGHT_CONTROL",
                message = "Could not toggle flashlight: ${e.message}"
            )
        }
    }
}
