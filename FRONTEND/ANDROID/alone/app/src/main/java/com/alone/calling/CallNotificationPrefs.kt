package com.alone.calling

import android.content.Context

/**
 * Persistent preferences for Call Notifications and explicitly authorized Auto Mode.
 */
object CallNotificationPrefs {
    private const val PREFS_NAME = "alone_call_notifications_prefs"
    private const val KEY_ENABLED = "call_notifications_enabled"
    private const val KEY_AUTO_MODE = "call_auto_mode_authorized_v2"
    private const val KEY_AUTO_MESSAGE = "call_auto_mode_message"
    private const val DEFAULT_AUTO_MESSAGE = "I am currently busy with work. I will call you back soon."

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isAutoModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_MODE, false)

    fun setAutoModeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_MODE, enabled).apply()
    }

    fun getAutoModeMessage(context: Context): String =
        prefs(context).getString(KEY_AUTO_MESSAGE, DEFAULT_AUTO_MESSAGE) ?: DEFAULT_AUTO_MESSAGE

    fun setAutoModeMessage(context: Context, message: String) {
        val clean = message.trim().ifEmpty { DEFAULT_AUTO_MESSAGE }
        prefs(context).edit().putString(KEY_AUTO_MESSAGE, clean).apply()
    }
}
