package com.alone.integrations.voice.wake

import android.content.Context
import android.content.SharedPreferences

/**
 * Persistent settings for the ALONE wake detection engine.
 */
class AloneWakeSettings(context: Context) {

    companion object {
        private const val PREFS_NAME = "alone_wake_settings"
        private const val KEY_WAKE_ENABLED = "wake_word_enabled"
        private const val KEY_WAKE_SENSITIVITY = "wake_word_sensitivity"
        private const val KEY_SCREEN_ON_ONLY = "wake_screen_on_only"
        private const val KEY_PRIMARY_KEYWORD = "wake_primary_keyword"
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isWakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_ENABLED, value).apply()

    var sensitivity: Float
        get() = prefs.getFloat(KEY_WAKE_SENSITIVITY, 0.75f)
        set(value) = prefs.edit().putFloat(KEY_WAKE_SENSITIVITY, value).apply()

    var isScreenOnOnly: Boolean
        get() = prefs.getBoolean(KEY_SCREEN_ON_ONLY, true)
        set(value) = prefs.edit().putBoolean(KEY_SCREEN_ON_ONLY, value).apply()

    var primaryKeyword: String
        get() = prefs.getString(KEY_PRIMARY_KEYWORD, "ALONE") ?: "ALONE"
        set(value) = prefs.edit().putString(KEY_PRIMARY_KEYWORD, value).apply()

    fun toConfig(): AloneWakeConfig {
        return AloneWakeConfig(
            primaryWakeWord = primaryKeyword,
            isEnabled = isWakeWordEnabled,
            sensitivity = sensitivity,
            enableScreenOnOnly = isScreenOnOnly
        )
    }
}
