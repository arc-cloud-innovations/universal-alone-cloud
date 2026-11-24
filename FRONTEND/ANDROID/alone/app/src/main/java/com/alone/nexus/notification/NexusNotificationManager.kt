package com.alone.nexus.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.alone.R
import com.alone.nexus.model.DeviceIdentityProof

class NexusNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "alone_nexus_channel_v3"
        const val CHANNEL_NAME = "ALONE Device Authorization"
        const val NOTIFICATION_ID_BASE = 8800
        const val ACTION_APPROVE_PAIRING = "com.alone.nexus.ACTION_APPROVE_PAIRING"
        const val ACTION_REJECT_PAIRING = "com.alone.nexus.ACTION_REJECT_PAIRING"
        const val EXTRA_PAIRING_ID = "extra_pairing_id"
        const val EXTRA_DEVICE_NAME = "extra_device_name"
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Authorization alerts when devices on your Wi-Fi request to connect to ALONE Brain"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
                setShowBadge(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setSound(soundUri, audioAttributes)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showPairingRequestNotification(proof: DeviceIdentityProof) {
        val notifId = NOTIFICATION_ID_BASE + (proof.pairingId.hashCode() and 0x7FFF)

        // Open App Intent to Settings -> nexus_connect
        val openIntent = Intent(context, com.alone.settings.AloneSettingsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(com.alone.settings.AloneSettingsActivity.EXTRA_START_DESTINATION, "nexus_connect")
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Authorize Intent
        val approveIntent = Intent(context, NexusActionReceiver::class.java).apply {
            action = ACTION_APPROVE_PAIRING
            putExtra(EXTRA_PAIRING_ID, proof.pairingId)
            putExtra(EXTRA_DEVICE_NAME, proof.deviceName)
        }
        val approvePendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            approveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Decline Intent
        val rejectIntent = Intent(context, NexusActionReceiver::class.java).apply {
            action = ACTION_REJECT_PAIRING
            putExtra(EXTRA_PAIRING_ID, proof.pairingId)
            putExtra(EXTRA_DEVICE_NAME, proof.deviceName)
        }
        val rejectPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            rejectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_gemini_mic)
            .setContentTitle("ALONE Brain: Device Request")
            .setContentText("${proof.deviceName} (${proof.platform}) wants to connect")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "Device: " + proof.deviceName + " (" + proof.platform + ")\n" +
                "Connection: Authorized via Agent Code\n\n" +
                "Tap Authorize to grant access, or Decline to reject."
            ))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 300, 150, 300))
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .setFullScreenIntent(openPendingIntent, false)
            .addAction(0, "Authorize", approvePendingIntent)
            .addAction(0, "Decline", rejectPendingIntent)
            .build()

        notificationManager.notify(notifId, notification)
    }

    fun dismissNotification(pairingId: String) {
        val notifId = NOTIFICATION_ID_BASE + (pairingId.hashCode() and 0x7FFF)
        notificationManager.cancel(notifId)
    }
}
