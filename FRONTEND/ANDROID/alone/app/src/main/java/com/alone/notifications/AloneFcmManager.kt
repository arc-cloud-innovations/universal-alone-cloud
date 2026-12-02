package com.alone.notifications

import android.content.Context
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging

/**
 * Helper to manage FCM tokens and trigger initial push registration.
 */
object AloneFcmManager {
    private const val TAG = "AloneFcmManager"

    fun initialize(context: Context, onTokenReceived: ((String) -> Unit)? = null) {
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    Log.w(TAG, "Fetching FCM registration token failed", task.exception)
                    return@addOnCompleteListener
                }

                val token = task.result
                Log.d(TAG, "Current FCM Token: $token")
                AloneFirebaseMessagingService.saveStoredToken(context, token)
                AloneFirebaseMessagingService.syncTokenToSupabase(context, token)
                onTokenReceived?.invoke(token)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing FCM: ${e.message}")
        }
    }

    fun getOrFetchToken(context: Context, callback: (String?) -> Unit) {
        val stored = AloneFirebaseMessagingService.getStoredToken(context)
        if (!stored.isNullOrBlank()) {
            callback(stored)
            return
        }

        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result
                    AloneFirebaseMessagingService.saveStoredToken(context, token)
                    AloneFirebaseMessagingService.syncTokenToSupabase(context, token)
                    callback(token)
                } else {
                    callback(null)
                }
            }
        } catch (e: Exception) {
            callback(null)
        }
    }

    fun sendLocalNotification(context: Context, title: String, body: String) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                AloneFirebaseMessagingService.PUSH_CHANNEL_ID,
                AloneFirebaseMessagingService.PUSH_CHANNEL_NAME,
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Important updates, AI assistant responses, and task notifications"
                enableLights(true)
                enableVibration(true)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val intent = android.content.Intent(context, com.alone.MainActivity::class.java).apply {
            flags = android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntent = android.app.PendingIntent.getActivity(
            context,
            System.currentTimeMillis().toInt(),
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) android.app.PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val defaultSound = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)

        val notificationBuilder = androidx.core.app.NotificationCompat.Builder(context, AloneFirebaseMessagingService.PUSH_CHANNEL_ID)
            .setSmallIcon(com.alone.R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setSound(defaultSound)
            .setContentIntent(pendingIntent)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(androidx.core.app.NotificationCompat.DEFAULT_ALL)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_MAX)

        val notificationId = (System.currentTimeMillis() % 10000).toInt()
        notificationManager.notify(notificationId, notificationBuilder.build())
    }
}
