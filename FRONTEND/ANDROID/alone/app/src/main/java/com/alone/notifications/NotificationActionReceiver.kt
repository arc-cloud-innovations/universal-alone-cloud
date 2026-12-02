package com.alone.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.alone.assistant.AloneAssistantController

/**
 * Handles quick-action broadcast clicks from the persistent ALONE notification.
 * Enables one-tap pause/resume of the background microphone (clearing the green status-bar privacy dot).
 */
class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "NotificationActionRx"
        const val ACTION_PAUSE_MIC = "com.alone.action.PAUSE_MIC"
        const val ACTION_RESUME_MIC = "com.alone.action.RESUME_MIC"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val controller = AloneAssistantController.getOrCreate(context)
        val notificationHandler = NotificationHandler(context)

        when (action) {
            ACTION_PAUSE_MIC -> {
                Log.i(TAG, "User tapped 'Pause Mic' action in notification.")
                controller.isBackgroundWakeWordEnabled = false
                controller.wakeWordManager.pause()
                notificationHandler.updateNotification(
                    statusText = "ALONE Standby (Mic Paused) — Tap Resume to Listen",
                    isMicPaused = true
                )
            }
            ACTION_RESUME_MIC -> {
                Log.i(TAG, "User tapped 'Resume Mic' action in notification.")
                controller.isBackgroundWakeWordEnabled = true
                controller.wakeWordManager.resume()
                notificationHandler.updateNotification(
                    statusText = "ALONE Standby — Listening for \"Hey ALONE\"",
                    isMicPaused = false
                )
            }
        }
    }
}
