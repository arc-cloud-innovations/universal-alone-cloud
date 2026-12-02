package com.alone.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.alone.MainActivity
import com.alone.R

/**
 * Handles persistent Foreground Service notifications and state banners.
 */
class NotificationHandler(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "alone_assistant_channel"
        const val NOTIFICATION_ID = 1001
        private const val CHANNEL_NAME = "ALONE Assistant Background Service"
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors locally for 'Hey ALONE'"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun buildForegroundNotification(
        statusText: String = "ALONE Standby — Listening for \"Hey ALONE\"",
        isMicPaused: Boolean = false
    ): Notification {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val speakIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(MainActivity.EXTRA_TRIGGER_CAPTURE, true)
        }
        val speakPendingIntent = PendingIntent.getActivity(
            context,
            1,
            speakIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val micActionIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = if (isMicPaused) NotificationActionReceiver.ACTION_RESUME_MIC else NotificationActionReceiver.ACTION_PAUSE_MIC
        }
        val micActionPendingIntent = PendingIntent.getBroadcast(
            context,
            2,
            micActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val micActionTitle = if (isMicPaused) "Resume Mic" else "Pause Mic"
        val micActionIcon = if (isMicPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("ALONE Digital Assistant")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .addAction(micActionIcon, micActionTitle, micActionPendingIntent)
            .addAction(android.R.drawable.ic_btn_speak_now, "Speak Command", speakPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun updateNotification(statusText: String, isMicPaused: Boolean = false) {
        val notification = buildForegroundNotification(statusText, isMicPaused)
        notificationManager.notify(NOTIFICATION_ID, notification)
    }
}
