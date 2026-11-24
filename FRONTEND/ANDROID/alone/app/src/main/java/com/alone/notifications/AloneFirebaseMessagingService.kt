package com.alone.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.alone.MainActivity
import com.alone.R
import com.alone.auth.SupabaseAuthManager
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Enterprise Firebase Cloud Messaging (FCM) Service for ALONE.
 * Handles incoming push notifications, background AI alerts, and token sync to Supabase.
 */
class AloneFirebaseMessagingService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "AloneFCMService"
        const val PUSH_CHANNEL_ID = "alone_cloud_notifications"
        const val PUSH_CHANNEL_NAME = "ALONE Cloud Notifications"
        const val PREFS_FCM = "alone_fcm_prefs"
        const val KEY_FCM_TOKEN = "fcm_device_token"

        fun getStoredToken(context: Context): String? {
            val prefs = context.getSharedPreferences(PREFS_FCM, Context.MODE_PRIVATE)
            return prefs.getString(KEY_FCM_TOKEN, null)
        }

        fun saveStoredToken(context: Context, token: String) {
            val prefs = context.getSharedPreferences(PREFS_FCM, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_FCM_TOKEN, token).apply()
        }

        /**
         * Uploads FCM token to Supabase profiles table for the authenticated user.
         */
        fun syncTokenToSupabase(context: Context, token: String) {
            val auth = SupabaseAuthManager.getInstance(context)
            val user = auth.getCurrentUser() ?: return
            if (user.isGuest || user.accessToken.isNullOrBlank()) return

            val client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build()

            val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            scope.launch {
                try {
                    val payload = JSONObject().apply {
                        put("id", user.id)
                        put("fcm_token", token)
                        put("device_model", Build.MODEL)
                    }
                    val jsonMedia = "application/json; charset=utf-8".toMediaType()
                    val targetUrl = "${auth.supabaseUrl}/rest/v1/profiles"
                    val authHeader = if (!user.accessToken.isNullOrBlank() && user.accessToken.startsWith("ey") && user.accessToken.count { it == '.' } == 2) {
                        "Bearer ${user.accessToken}"
                    } else {
                        "Bearer ${auth.anonKey}"
                    }
                    val request = Request.Builder()
                        .url(targetUrl)
                        .addHeader("apikey", auth.anonKey)
                        .addHeader("Authorization", authHeader)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "resolution=merge-duplicates")
                        .post(payload.toString().toRequestBody(jsonMedia))
                        .build()

                    client.newCall(request).execute().use { response ->
                        Log.d(TAG, "Supabase FCM token sync result: ${response.code}")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to sync FCM token to Supabase: ${e.message}")
                }
            }
        }
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "New FCM Token received: $token")
        saveStoredToken(applicationContext, token)
        syncTokenToSupabase(applicationContext, token)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d(TAG, "From: ${remoteMessage.from}")

        val title = remoteMessage.notification?.title
            ?: remoteMessage.data["title"]
            ?: "ALONE AI"
        val body = remoteMessage.notification?.body
            ?: remoteMessage.data["body"]
            ?: remoteMessage.data["message"]
            ?: "You have a new update from ALONE."

        val conversationId = remoteMessage.data["conversation_id"]

        showNotification(title, body, conversationId)
    }

    private fun showNotification(title: String, body: String, conversationId: String?) {
        val notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                PUSH_CHANNEL_ID,
                PUSH_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Important updates, AI assistant responses, and task notifications"
                enableLights(true)
                enableVibration(true)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!conversationId.isNullOrBlank()) {
                putExtra("conversation_id", conversationId)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notificationBuilder = NotificationCompat.Builder(this, PUSH_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setSound(defaultSound)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)

        val notificationId = (System.currentTimeMillis() % 10000).toInt()
        Log.i(TAG, "Showing notification #$notificationId: $title - $body")
        notificationManager.notify(notificationId, notificationBuilder.build())
    }
}
