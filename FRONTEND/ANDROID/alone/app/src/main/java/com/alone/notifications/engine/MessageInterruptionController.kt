package com.alone.notifications.engine

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.alone.assistant.AloneAssistantController
import com.alone.assistant.AssistantState
import com.alone.notifications.AloneNotificationAccessManager

sealed class InterruptionDecision {
    object Allow : InterruptionDecision()
    object QueueForLater : InterruptionDecision()
    data class Suppress(val reason: String) : InterruptionDecision()
}

/**
 * Evaluates real-time device interruption state (Do Not Disturb, phone calls,
 * screen lock status, and active ALONE speech states) before allowing voice announcements.
 */
class MessageInterruptionController(private val context: Context) {

    companion object {
        private const val TAG = "Alone/MsgInterruption"
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager

    /**
     * Determines whether an incoming message can trigger an immediate voice announcement.
     */
    fun evaluate(
        messageAwarenessEnabled: Boolean,
        announceNewMessages: Boolean,
        suppressDuringCalls: Boolean,
        suppressDuringDnd: Boolean,
        lockScreenBehavior: String
    ): InterruptionDecision {
        // 1. Feature master toggles
        if (!messageAwarenessEnabled) {
            return InterruptionDecision.Suppress("Message Awareness is disabled in ALONE Settings")
        }
        if (!announceNewMessages) {
            return InterruptionDecision.Suppress("Announce New Messages is toggled OFF")
        }

        // 2. Notification access state
        if (!AloneNotificationAccessManager.isNotificationAccessEnabled(context)) {
            return InterruptionDecision.Suppress("Notification Access permission is not granted")
        }

        // 3. Active Phone Call Check
        if (suppressDuringCalls && isInCall()) {
            Log.d(TAG, "Suppressed message announcement: User is in an active phone call.")
            return InterruptionDecision.Suppress("Phone call is in progress")
        }

        // 4. Do Not Disturb Check
        if (suppressDuringDnd && isDoNotDisturbActive()) {
            Log.d(TAG, "Suppressed message announcement: Do Not Disturb is active.")
            return InterruptionDecision.Suppress("Do Not Disturb is active")
        }

        // 5. Lock-screen Check
        if (isDeviceLocked() && lockScreenBehavior == "NONE") {
            Log.d(TAG, "Suppressed message announcement: Device is locked and lock screen announcements are disabled.")
            return InterruptionDecision.Suppress("Device locked with lock screen announcements disabled")
        }

        // 6. Current ALONE Assistant State Check
        // If ALONE is currently speaking a response or actively listening to the user, DO NOT abruptly cut off!
        val controller = AloneAssistantController.instance
        if (controller != null) {
            val state = controller.currentState
            if (state == AssistantState.RESPONDING ||
                state == AssistantState.LISTENING ||
                state == AssistantState.ACTIVATING ||
                state == AssistantState.ASSISTANT_ACTIVATED
            ) {
                Log.i(TAG, "Assistant is currently active ($state). Queuing message event.")
                return InterruptionDecision.QueueForLater
            }
        }

        return InterruptionDecision.Allow
    }

    fun isInCall(): Boolean {
        return try {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
            if (telecomManager != null && telecomManager.isInCall) {
                return true
            }
            val mode = audioManager?.mode ?: AudioManager.MODE_NORMAL
            mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_RINGTONE
        } catch (e: Exception) {
            false
        }
    }

    fun isDoNotDisturbActive(): Boolean {
        return try {
            val filter = notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            filter != NotificationManager.INTERRUPTION_FILTER_ALL && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        } catch (e: Exception) {
            false
        }
    }

    fun isDeviceLocked(): Boolean {
        return try {
            keyguardManager?.isKeyguardLocked ?: false
        } catch (e: Exception) {
            false
        }
    }
}
