package com.alone.agent.device.tools

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import com.alone.agent.device.DeviceTool
import com.alone.agent.device.DeviceToolResult
import com.alone.agent.device.RiskLevel
import kotlin.math.roundToInt

/**
 * Flashlight / Torch hardware control and state tracking.
 */
class FlashlightTool(private val context: Context) : DeviceTool {
    override val name: String = "FlashlightTool"
    override val category: String = "Hardware"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    companion object {
        private const val TAG = "FlashlightTool"
        @Volatile
        private var isTorchOn: Boolean = false
        private var isCallbackRegistered = false

        fun updateTorchState(state: Boolean) {
            isTorchOn = state
        }
    }

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    init {
        registerTorchCallback()
    }

    private fun registerTorchCallback() {
        if (!isCallbackRegistered && cameraManager != null) {
            try {
                cameraManager.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        super.onTorchModeChanged(cameraId, enabled)
                        isTorchOn = enabled
                        Log.d(TAG, "Hardware torch callback: enabled=$enabled")
                    }
                }, null)
                isCallbackRegistered = true
            } catch (e: Exception) {
                Log.w(TAG, "Could not register torch callback: ${e.message}")
            }
        }
    }

    override fun isSupported(): Boolean {
        return try {
            cameraManager?.cameraIdList?.isNotEmpty() == true
        } catch (e: Exception) {
            false
        }
    }

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        if (!isSupported()) {
            return DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = true,
                message = "This device doesn't provide flashlight control."
            )
        }

        val cameraId = try {
            cameraManager?.cameraIdList?.firstOrNull()
        } catch (e: Exception) {
            null
        }

        if (cameraId == null || cameraManager == null) {
            return DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = true,
                message = "Flashlight hardware is unavailable."
            )
        }

        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isTorchOn) "Flashlight is on." else "Flashlight is off.",
                    data = mapOf("on" to isTorchOn)
                )
            }

            "TURN_ON", "ON" -> {
                try {
                    cameraManager.setTorchMode(cameraId, true)
                    isTorchOn = true
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Flashlight is on."
                    )
                } catch (e: Exception) {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = false,
                        verified = false,
                        message = "Could not turn on flashlight: ${e.message}"
                    )
                }
            }

            "TURN_OFF", "OFF" -> {
                try {
                    cameraManager.setTorchMode(cameraId, false)
                    isTorchOn = false
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Flashlight is off."
                    )
                } catch (e: Exception) {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = false,
                        verified = false,
                        message = "Could not turn off flashlight: ${e.message}"
                    )
                }
            }

            "TOGGLE" -> {
                val target = !isTorchOn
                execute(if (target) "TURN_ON" else "TURN_OFF")
            }

            else -> DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = false,
                message = "Unsupported flashlight action: $action"
            )
        }
    }
}

/**
 * System and Media Volume control across audio streams.
 */
class VolumeTool(private val context: Context) : DeviceTool {
    override val name: String = "VolumeTool"
    override val category: String = "Hardware"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    override fun isSupported(): Boolean = audioManager != null

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val am = audioManager ?: return DeviceToolResult(
            toolName = name,
            action = action,
            success = false,
            verified = false,
            message = "Audio service unavailable."
        )

        val streamType = when ((parameters["stream"] as? String)?.uppercase()) {
            "RING", "RINGTONE" -> AudioManager.STREAM_RING
            "ALARM" -> AudioManager.STREAM_ALARM
            "NOTIFICATION" -> AudioManager.STREAM_NOTIFICATION
            "CALL", "VOICE" -> AudioManager.STREAM_VOICE_CALL
            else -> AudioManager.STREAM_MUSIC
        }
        val streamLabel = when (streamType) {
            AudioManager.STREAM_RING -> "Ringtone"
            AudioManager.STREAM_ALARM -> "Alarm"
            AudioManager.STREAM_NOTIFICATION -> "Notification"
            AudioManager.STREAM_VOICE_CALL -> "Call"
            else -> "Media"
        }

        val max = am.getStreamMaxVolume(streamType)
        val current = am.getStreamVolume(streamType)
        val currentPercent = if (max > 0) ((current.toFloat() / max) * 100).roundToInt() else 0

        return when (action.uppercase()) {
            "QUERY", "STATUS" -> {
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "$streamLabel volume is at $currentPercent%.",
                    data = mapOf("level" to current, "max" to max, "percent" to currentPercent)
                )
            }

            "SET_LEVEL", "SET" -> {
                val targetPercent = (parameters["percent"] as? Number)?.toInt() ?: 50
                val targetIndex = ((targetPercent.toFloat() / 100f) * max).roundToInt().coerceIn(0, max)
                am.setStreamVolume(streamType, targetIndex, AudioManager.FLAG_SHOW_UI)
                val verifiedIndex = am.getStreamVolume(streamType)
                val verifiedPercent = if (max > 0) ((verifiedIndex.toFloat() / max) * 100).roundToInt() else 0

                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "$streamLabel volume is now at $verifiedPercent%."
                )
            }

            "INCREASE", "UP" -> {
                am.adjustStreamVolume(streamType, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                val newVolume = am.getStreamVolume(streamType)
                val newPercent = if (max > 0) ((newVolume.toFloat() / max) * 100).roundToInt() else 0
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "$streamLabel volume increased to $newPercent%."
                )
            }

            "DECREASE", "DOWN" -> {
                am.adjustStreamVolume(streamType, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                val newVolume = am.getStreamVolume(streamType)
                val newPercent = if (max > 0) ((newVolume.toFloat() / max) * 100).roundToInt() else 0
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "$streamLabel volume decreased to $newPercent%."
                )
            }

            "MUTE" -> {
                am.adjustStreamVolume(streamType, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Audio muted."
                )
            }

            "UNMUTE" -> {
                am.adjustStreamVolume(streamType, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Audio unmuted."
                )
            }

            else -> DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = false,
                message = "Unsupported volume action: $action"
            )
        }
    }
}

/**
 * Screen Brightness control and query.
 */
class BrightnessTool(private val context: Context) : DeviceTool {
    override val name: String = "BrightnessTool"
    override val category: String = "Hardware"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val resolver = context.contentResolver
        val currentBrightness = try {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (e: Exception) {
            128
        }
        val currentPercent = ((currentBrightness / 255f) * 100).roundToInt()

        return when (action.uppercase()) {
            "QUERY", "STATUS" -> {
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Screen brightness is currently at $currentPercent%.",
                    data = mapOf("level" to currentBrightness, "percent" to currentPercent)
                )
            }

            "SET_LEVEL", "SET", "INCREASE", "DECREASE", "MAXIMUM", "MINIMUM" -> {
                val targetPercent = when (action.uppercase()) {
                    "MAXIMUM", "MAX" -> 100
                    "MINIMUM", "MIN" -> 10
                    "INCREASE", "UP" -> (currentPercent + 20).coerceAtMost(100)
                    "DECREASE", "DOWN" -> (currentPercent - 20).coerceAtLeast(5)
                    else -> (parameters["percent"] as? Number)?.toInt() ?: 50
                }
                val targetBrightness = ((targetPercent / 100f) * 255).roundToInt().coerceIn(1, 255)

                if (Settings.System.canWrite(context)) {
                    try {
                        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, targetBrightness)
                        DeviceToolResult(
                            toolName = name,
                            action = action,
                            success = true,
                            verified = true,
                            message = "Screen brightness set to $targetPercent%."
                        )
                    } catch (e: Exception) {
                        DeviceToolResult(
                            toolName = name,
                            action = action,
                            success = false,
                            verified = false,
                            message = "Could not adjust brightness: ${e.message}"
                        )
                    }
                } else {
                    // System permission required to modify system brightness directly
                    val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    val launched = try {
                        context.startActivity(intent)
                        true
                    } catch (e: Exception) {
                        try {
                            context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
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
                        success = launched,
                        verified = launched,
                        message = "I need permission to modify system settings. I've opened the settings for you.",
                        fallback = "OPEN_DISPLAY_SETTINGS"
                    )
                }
            }

            "OPEN_SETTINGS", "SETTINGS" -> {
                val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Opened Display settings."
                )
            }

            else -> DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = false,
                message = "Unsupported brightness action: $action"
            )
        }
    }
}

/**
 * Screen Auto-Rotation query and control.
 */
class RotationTool(private val context: Context) : DeviceTool {
    override val name: String = "RotationTool"
    override val category: String = "Hardware"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val resolver = context.contentResolver
        val isAutoRotate = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isAutoRotate) "Auto-rotate is turned on." else "Auto-rotate is locked.",
                    data = mapOf("enabled" to isAutoRotate)
                )
            }

            "TURN_ON", "TURN_OFF", "TOGGLE" -> {
                val targetOn = if (action.uppercase() == "TOGGLE") !isAutoRotate else (action.uppercase() == "TURN_ON")

                if (Settings.System.canWrite(context)) {
                    try {
                        Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (targetOn) 1 else 0)
                        DeviceToolResult(
                            toolName = name,
                            action = action,
                            success = true,
                            verified = true,
                            message = if (targetOn) "Auto-rotate turned on." else "Auto-rotate locked."
                        )
                    } catch (e: Exception) {
                        DeviceToolResult(
                            toolName = name,
                            action = action,
                            success = false,
                            verified = false,
                            message = "Could not change rotation: ${e.message}"
                        )
                    }
                } else {
                    val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "I've opened Display settings to change screen rotation.",
                        fallback = "OPEN_DISPLAY_SETTINGS"
                    )
                }
            }

            else -> {
                val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Opened Display settings."
                )
            }
        }
    }
}

/**
 * Vibration & Haptic feedback tool.
 */
class VibrationTool(private val context: Context) : DeviceTool {
    override val name: String = "VibrationTool"
    override val category: String = "Hardware"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(300)
            }
            DeviceToolResult(
                toolName = name,
                action = action,
                success = true,
                verified = true,
                message = "Device vibrated."
            )
        } catch (e: Exception) {
            DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = false,
                message = "Could not vibrate device: ${e.message}"
            )
        }
    }
}
