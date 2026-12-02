package com.alone.agent.device.tools

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import com.alone.accessibility.AloneAccessibilityService
import com.alone.actions.OpenAppAction
import com.alone.agent.device.DeviceTool
import com.alone.agent.device.DeviceToolResult
import com.alone.agent.device.RiskLevel

/**
 * Media playback controls (Play, Pause, Toggle, Next, Previous).
 */
class MediaPlaybackTool(private val context: Context) : DeviceTool {
    override val name: String = "MediaPlaybackTool"
    override val category: String = "Media"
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

        val keycode = when (action.uppercase()) {
            "PLAY" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "PAUSE" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "NEXT", "NEXT_TRACK" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "PREVIOUS", "PREV", "PREVIOUS_TRACK" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }

        val eventDown = KeyEvent(KeyEvent.ACTION_DOWN, keycode)
        val eventUp = KeyEvent(KeyEvent.ACTION_UP, keycode)
        am.dispatchMediaKeyEvent(eventDown)
        am.dispatchMediaKeyEvent(eventUp)

        val verb = when (keycode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> "Resumed playback."
            KeyEvent.KEYCODE_MEDIA_PAUSE -> "Paused playback."
            KeyEvent.KEYCODE_MEDIA_NEXT -> "Skipped to next track."
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "Playing previous track."
            else -> "Toggled media playback."
        }

        return DeviceToolResult(
            toolName = name,
            action = action,
            success = true,
            verified = true,
            message = verb
        )
    }
}

/**
 * Global system navigation (Home, Back, Recents, Notifications, Quick Settings, Lock Screen).
 */
class GlobalNavigationTool(private val context: Context) : DeviceTool {
    override val name: String = "GlobalNavigationTool"
    override val category: String = "Actions"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            AloneAccessibilityService.openAccessibilitySettings(context)
            return DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = false,
                message = "Accessibility service is not active. I've opened Accessibility Settings for you — please find ALONE under Installed apps or services and turn it on."
            )
        }

        val target = (parameters["target"] as? String)?.uppercase() ?: action.uppercase()
        val success = when (target) {
            "HOME" -> a11y.navigateHome()
            "BACK" -> a11y.navigateBack()
            "RECENTS" -> a11y.openRecents()
            "NOTIFICATIONS" -> a11y.openNotifications()
            "QUICK_SETTINGS", "QUICKSETTINGS" -> a11y.openQuickSettings()
            "LOCK_SCREEN", "LOCK" -> a11y.lockScreen()
            else -> false
        }

        val message = if (success) {
            when (target) {
                "HOME" -> "Navigated Home."
                "BACK" -> "Navigated Back."
                "RECENTS" -> "Opened recent apps."
                "NOTIFICATIONS" -> "Opened notifications."
                "QUICK_SETTINGS", "QUICKSETTINGS" -> "Opened Quick Settings."
                "LOCK_SCREEN", "LOCK" -> "Locked screen."
                else -> "Performed navigation."
            }
        } else {
            "Could not perform $target navigation."
        }

        return DeviceToolResult(
            toolName = name,
            action = action,
            success = success,
            verified = success,
            message = message
        )
    }
}

/**
 * System screenshot capture tool.
 */
class ScreenshotTool(private val context: Context) : DeviceTool {
    override val name: String = "ScreenshotTool"
    override val category: String = "Actions"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y != null) {
            val success = a11y.takeScreenshot()
            if (success) {
                return DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Screenshot captured."
                )
            }
        }

        return DeviceToolResult(
            toolName = name,
            action = action,
            success = false,
            verified = false,
            message = "I don't have permission to capture the screen in the current state. Please enable ALONE in Accessibility settings."
        )
    }
}

/**
 * Application launcher tool.
 */
class AppLauncherTool(private val context: Context) : DeviceTool {
    override val name: String = "AppLauncherTool"
    override val category: String = "Actions"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    private val openAppAction = OpenAppAction(context)

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val targetApp = (parameters["target"] as? String) ?: action
        val res = openAppAction.execute(targetApp)

        return DeviceToolResult(
            toolName = name,
            action = action,
            success = res.success,
            verified = res.success,
            message = res.message,
            data = mapOf("targetPackage" to (res.targetPackage ?: ""))
        )
    }
}
