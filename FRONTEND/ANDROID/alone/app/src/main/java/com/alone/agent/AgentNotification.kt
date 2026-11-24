package com.alone.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Manages foreground task notifications with Pause and Cancel controls (Section 46).
 */
class AgentNotification(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "alone_agent_channel"
        const val NOTIFICATION_ID = 4001
    }

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ALONE Agent Tasks",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live status of autonomous actions performed by ALONE"
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    fun buildNotification(goal: String, currentStep: String): Notification {
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("ALONE Task in Progress")
            .setContentText("$goal — $currentStep")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
