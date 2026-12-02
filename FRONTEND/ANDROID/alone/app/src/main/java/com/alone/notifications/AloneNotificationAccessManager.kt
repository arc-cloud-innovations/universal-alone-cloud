package com.alone.notifications

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/**
 * Manages detection and user onboarding for Android's Notification Access
 * (BIND_NOTIFICATION_LISTENER_SERVICE) permission.
 */
object AloneNotificationAccessManager {

    private const val TAG = "AloneNotificationAccess"

    /**
     * Checks whether the user has granted Notification Access to ALONE in Android Settings.
     */
    fun isNotificationAccessEnabled(context: Context): Boolean {
        if (AloneNotificationListenerService.isConnected) {
            return true
        }

        try {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            if (enabledPackages.contains(context.packageName)) {
                return true
            }
        } catch (e: Exception) {
            // fallback below
        }

        try {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            )
            if (flat != null && flat.contains(context.packageName)) {
                return true
            }
        } catch (e: Exception) {
            // ignore
        }

        return false
    }

    /**
     * Ensures the NotificationListenerService is bound and active via requestRebind.
     */
    fun ensureServiceBound(context: Context) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            if (isNotificationAccessEnabled(context)) {
                try {
                    val componentName = ComponentName(context, AloneNotificationListenerService::class.java)
                    android.service.notification.NotificationListenerService.requestRebind(componentName)
                    android.util.Log.i(TAG, "Requested rebind for AloneNotificationListenerService.")
                } catch (e: Exception) {
                    android.util.Log.w(TAG, "requestRebind failed: ${e.message}")
                }
            }
        }
    }

    /**
     * Launches the system Android settings screen where the user can toggle Notification Access.
     */
    fun openNotificationAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            // Fallback to general notification settings if listener settings unavailable
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(fallback)
        }
    }
}
