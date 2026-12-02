package com.alone

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import com.google.firebase.FirebaseApp

class AloneApplication : Application() {

    companion object {
        private const val TAG = "AloneApplication"
        lateinit var instance: AloneApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        try {
            FirebaseApp.initializeApp(this)
            Log.i(TAG, "Firebase initialized successfully.")
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseApp init warning: ${e.message}")
        }

        createNotificationChannels()
        com.alone.notifications.AloneNotificationAccessManager.ensureServiceBound(this)

        Log.i(TAG, "ALONE Application initialized on Android.")
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // 1. High-Priority Push Notification Channel for Cloud & AI alerts
            val pushChannel = NotificationChannel(
                "alone_cloud_notifications",
                "ALONE Cloud Notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Important updates, AI assistant responses, and task notifications"
                enableLights(true)
                enableVibration(true)
                setShowBadge(true)
                val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttributes = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .build()
                setSound(soundUri, audioAttributes)
            }

            // 2. Persistent Foreground Assistant Channel
            val assistantChannel = NotificationChannel(
                "alone_assistant_channel",
                "ALONE Assistant Background Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors locally for 'Hey ALONE'"
                setShowBadge(false)
            }

            notificationManager.createNotificationChannel(pushChannel)
            notificationManager.createNotificationChannel(assistantChannel)
        }
    }
}
