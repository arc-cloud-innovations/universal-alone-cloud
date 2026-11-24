package com.alone.assistant

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager

/**
 * Tracks runtime device context, power/screen state, and active session properties.
 */
data class AssistantSession(
    val sessionId: String = System.currentTimeMillis().toString(),
    var rawQuery: String = "",
    var resolvedIntent: String = "",
    var isScreenOn: Boolean = true,
    var isDeviceLocked: Boolean = false,
    var screenContextText: String = "",
    var hasScreenContext: Boolean = false
) {
    companion object {
        fun createCurrent(context: Context): AssistantSession {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager

            val isInteractive = powerManager?.isInteractive ?: true
            val isLocked = keyguardManager?.isKeyguardLocked ?: false

            return AssistantSession(
                isScreenOn = isInteractive,
                isDeviceLocked = isLocked
            )
        }
    }
}
