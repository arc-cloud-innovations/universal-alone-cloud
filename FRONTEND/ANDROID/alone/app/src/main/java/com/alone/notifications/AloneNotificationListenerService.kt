package com.alone.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.alone.notifications.classifier.MessageApplicationClassifier
import com.alone.notifications.engine.AloneMessageEventProcessor

/**
 * Lightweight, event-driven Android NotificationListenerService for ALONE.
 *
 * BATTERY & ARCHITECTURE PRINCIPLES:
 * - NO infinite loops, NO polling threads, NO periodic wakelocks.
 * - Only wakes up when the Android OS delivers a notification event via onNotificationPosted().
 * - Immediately returns if the notification is not from a supported messaging application.
 * - Handled notifications are processed and then the service returns to idle.
 */
class AloneNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "Alone/NotifListener"

        @Volatile
        var isConnected: Boolean = false
            private set
    }

    private lateinit var classifier: MessageApplicationClassifier
    private lateinit var processor: AloneMessageEventProcessor

    private val powerButtonReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            val action = intent?.action ?: return
            if (action == android.content.Intent.ACTION_SCREEN_OFF || action == android.content.Intent.ACTION_SCREEN_ON) {
                val controller = com.alone.assistant.AloneAssistantController.instance ?: return
                if (controller.hasActiveMessageEvent ||
                    controller.voiceManager.isSpeaking() ||
                    controller.currentState == com.alone.assistant.AssistantState.SPEAKING ||
                    controller.currentState == com.alone.assistant.AssistantState.LISTENING) {
                    Log.i(TAG, "Power button event ($action) received in service -> halting informing.")
                    controller.stopNotificationInforming()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "AloneNotificationListenerService created.")
        classifier = MessageApplicationClassifier(applicationContext)
        processor = AloneMessageEventProcessor(applicationContext)

        try {
            val filter = android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_SCREEN_OFF)
                addAction(android.content.Intent.ACTION_SCREEN_ON)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(powerButtonReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(powerButtonReceiver, filter)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register power receiver in listener: ${e.message}")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(powerButtonReceiver)
        } catch (e: Exception) {}
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        Log.i(TAG, "AloneNotificationListenerService connected to Android system.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
        Log.i(TAG, "AloneNotificationListenerService disconnected from Android system. Attempting rebind...")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                requestRebind(android.content.ComponentName(this, AloneNotificationListenerService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Rebind attempt failed: ${e.message}")
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        isConnected = true

        try {
            // 1. Classify notification
            val event = classifier.classify(sbn) ?: return

            Log.i(TAG, "Notification event detected & accepted: ${event.toSanitizedLog()}")

            // 2. Delegate to event processor for duplicate check, DND evaluation, and activation
            processor.onMessageNotificationReceived(event)
        } catch (e: Exception) {
            Log.e(TAG, "Error handling posted notification: ${e.message}", e)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val key = sbn.key ?: return
        try {
            processor.onNotificationRemoved(key)
        } catch (e: Exception) {
            Log.w(TAG, "Error handling notification removal: ${e.message}")
        }
    }
}
