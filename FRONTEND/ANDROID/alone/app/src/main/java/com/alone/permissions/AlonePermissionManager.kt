package com.alone.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.alone.accessibility.AloneAccessibilityService

enum class PermissionState {
    GRANTED,
    DENIED,
    NOT_REQUIRED,
    RESTRICTED,
    USER_ACTION_REQUIRED
}

data class PermissionStatus(
    val id: String,
    val title: String,
    val description: String,
    val isGranted: Boolean,
    val isSystemProtected: Boolean = false,
    val rationale: String = "",
    val state: PermissionState = if (isGranted) PermissionState.GRANTED else PermissionState.DENIED
)

/**
 * 15.15 Central Permission Manager for ALONE.
 * Tracks GRANTED, DENIED, NOT_REQUIRED, RESTRICTED, USER_ACTION_REQUIRED.
 * Enforces strict on-demand evaluation: never silently requests unrelated permissions.
 */
class AlonePermissionManager(private val context: Context) {

    companion object {
        private const val TAG = "AlonePermissionManager"

        const val REQ_CODE_MIC = 6001
        const val REQ_CODE_NOTIF = 6002
        const val REQ_CODE_CAMERA = 6004
        const val REQ_CODE_CONTACTS = 6005
        const val REQ_CODE_CALENDAR = 6006
    }

    // --- Status Checkers ---

    fun getPermissionState(permission: String): PermissionState {
        return if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            PermissionState.GRANTED
        } else {
            PermissionState.DENIED
        }
    }

    fun getAccessibilityState(): PermissionState {
        return if (isAccessibilityEnabled()) PermissionState.GRANTED else PermissionState.USER_ACTION_REQUIRED
    }

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isAccessibilityEnabled(): Boolean {
        return AloneAccessibilityService.isEnabled(context)
    }

    fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCallPhonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCallNotificationsPermission(): Boolean {
        val phoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val contacts = hasContactsPermission()
        val callLog = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        val answerCalls = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ANSWER_PHONE_CALLS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
        return phoneState && contacts && callLog && answerCalls
    }

    fun hasCalendarPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasOverlayPermission(): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun hasNotificationListenerPermission(): Boolean {
        return com.alone.notifications.AloneNotificationAccessManager.isNotificationAccessEnabled(context)
    }

    fun hasDefaultAssistantRole(): Boolean {
        return com.alone.assistant.AloneAssistantRoleManager(context).isAloneDefaultAssistant()
    }

    fun hasBatteryOptimizationExemption(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        } catch (e: Exception) {
            false
        }
    }

    fun getAllPermissionStatuses(): List<PermissionStatus> {
        return listOf(
            PermissionStatus(
                id = "mic",
                title = "Microphone",
                description = "Voice input, speech recognition, and wake-word monitoring",
                isGranted = hasRecordAudioPermission(),
                rationale = "ALONE requires microphone access to listen to your voice commands."
            ),
            PermissionStatus(
                id = "notif",
                title = "Notifications",
                description = "Background task alerts, timers, and assistant updates",
                isGranted = hasNotificationPermission(),
                rationale = "Keeps you updated when long tasks finish in the background."
            ),
            PermissionStatus(
                id = "camera",
                title = "Camera",
                description = "Visual tool execution and vision analysis",
                isGranted = hasCameraPermission(),
                rationale = "Used on-demand when you ask ALONE to look at something."
            ),
            PermissionStatus(
                id = "contacts",
                title = "Contacts",
                description = "Search address book and place phone calls",
                isGranted = hasContactsPermission(),
                rationale = "Allows ALONE to find people in your contacts upon your request."
            ),
            PermissionStatus(
                id = "calendar",
                title = "Calendar",
                description = "Search and stage calendar events and reminders",
                isGranted = hasCalendarPermission(),
                rationale = "Allows ALONE to manage your schedule and appointments."
            ),
            PermissionStatus(
                id = "bluetooth",
                title = "Nearby Devices",
                description = "Connect to Bluetooth headsets and audio devices",
                isGranted = hasBluetoothPermission(),
                rationale = "Enables wireless hands-free audio with your Bluetooth earphones."
            ),
            PermissionStatus(
                id = "accessibility",
                title = "Accessibility Service",
                description = "Screen reading, UI interaction, and app control",
                isGranted = isAccessibilityEnabled(),
                isSystemProtected = true,
                rationale = "Required to see screen context, click buttons, and perform cross-app actions on your behalf."
            ),
            PermissionStatus(
                id = "notif_listener",
                title = "Notification Listener",
                description = "Detect incoming messages across WhatsApp, Telegram, and SMS",
                isGranted = hasNotificationListenerPermission(),
                isSystemProtected = true,
                rationale = "Allows ALONE to alert you of new incoming messages."
            ),
            PermissionStatus(
                id = "overlay",
                title = "Display Over Other Apps",
                description = "Show the floating assistant interface and liquid wave over any app",
                isGranted = hasOverlayPermission(),
                isSystemProtected = true,
                rationale = "Allows ALONE to draw its assistant overlay on top of other applications."
            ),
            PermissionStatus(
                id = "assistant_role",
                title = "Default Digital Assistant",
                description = "Summon ALONE via home button, corner swipe, or power key",
                isGranted = hasDefaultAssistantRole(),
                isSystemProtected = true,
                rationale = "Replaces the system default assistant with ALONE."
            )
        )
    }

    // --- Request Launchers ---

    fun requestMicrophone(activity: Activity) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            REQ_CODE_MIC
        )
    }

    fun requestNotifications(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQ_CODE_NOTIF
            )
        }
    }

    fun requestCallNotifications(activity: Activity) {
        val perms = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALL_LOG
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            perms.add(Manifest.permission.ANSWER_PHONE_CALLS)
        }
        ActivityCompat.requestPermissions(activity, perms.toTypedArray(), 1007)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val rm = activity.getSystemService(Context.ROLE_SERVICE) as? android.app.role.RoleManager
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING) &&
                    !rm.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
                ) {
                    @Suppress("DEPRECATION")
                    activity.startActivityForResult(
                        rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING),
                        1008
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    fun openAccessibilitySettings(context: Context) {
        AloneAccessibilityService.openAccessibilitySettings(context)
    }

    fun openNotificationListenerSettings(context: Context) {
        com.alone.notifications.AloneNotificationAccessManager.openNotificationAccessSettings(context)
    }

    fun openOverlaySettings(context: Context) {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Cannot open overlay settings: ${e.message}")
            openAppSystemSettings(context)
        }
    }

    fun openStorageSettings(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } else {
                openAppSystemSettings(context)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Cannot open storage settings: ${e.message}")
            openAppSystemSettings(context)
        }
    }

    fun openDefaultAssistantSettings(context: Context) {
        com.alone.assistant.AloneAssistantRoleManager(context).openAssistantSettings(context)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            openAppSystemSettings(context)
        }
    }

    fun openAppSystemSettings(targetContext: Context = context) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${targetContext.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            targetContext.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Cannot open app settings: ${e.message}")
        }
    }
}
