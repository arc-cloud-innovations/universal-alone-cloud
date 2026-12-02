package com.alone.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.alone.notifications.engine.MessageAwarenessDebugTracker
import com.alone.notifications.model.AloneMessageEvent

/**
 * Coordinates UI and voice activation for background message announcements.
 * Reuses the existing ALONE Digital Assistant UI (AloneVoiceInteractionSession / AloneAssistantActivity)
 * without creating duplicate visual designs.
 */
class AloneAssistantActivationManager(private val context: Context) {

    companion object {
        private const val TAG = "Alone/ActivationMgr"
        const val EXTRA_MESSAGE_ANNOUNCEMENT = "extra_message_announcement"
        const val EXTRA_MESSAGE_PACKAGE = "extra_message_package"
        const val EXTRA_MESSAGE_SENDER = "extra_message_sender"
        const val EXTRA_MESSAGE_PREVIEW = "extra_message_preview"
        const val EXTRA_MESSAGE_KEY = "extra_message_key"
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Activates ALONE background announcement for an incoming message.
     * When user is in any application (e.g. Play Store), displays the liquid voice wave in the
     * top marked capsule frame, informs the notification with speech and visual text, then exits.
     */
    fun activateForMessage(
        event: AloneMessageEvent,
        announcement: String,
        showUi: Boolean = false
    ) {
        mainHandler.post {
            Log.i(TAG, "Activating ALONE Assistant for message: \"$announcement\" (showUi=$showUi)")

            val controller = AloneAssistantController.getOrCreate(context)
            controller.setActiveMessageEvent(event)

            if (showUi && AloneNonDisturbingWaveOverlay.canDraw(context)) {
                Log.i(TAG, "Displaying fixed liquid wave notification island at top marked frame.")
                AloneNonDisturbingWaveOverlay.show(context, event, announcement) {
                    controller.announceMessageThenListen(
                        announcementText = announcement,
                        event = event,
                        enableFollowUpListening = true,
                        autoExitAfterAnnouncement = false
                    )
                }
            } else {
                Log.i(TAG, "Visual notification frame disabled (showUi=$showUi); announcing via voice with interactive follow-up.")
                controller.announceMessageThenListen(
                    announcementText = announcement,
                    event = event,
                    enableFollowUpListening = true,
                    autoExitAfterAnnouncement = false
                )
            }

            MessageAwarenessDebugTracker.recordEvent(
                packageName = event.packageName,
                applicationName = event.applicationName ?: "Messages",
                sender = event.senderName,
                wasProcessed = true,
                wasActivated = true,
                statusOrReason = "Activated: Top Liquid Wave Notification Island",
                announcement = announcement
            )
        }
    }

    /**
     * Test trigger to demonstrate the top liquid wave notification island in any active app.
     */
    fun testLiquidWaveNotification(
        appName: String = "Play Store",
        sender: String = "Google Play",
        preview: String = "Your ALONE AI update is ready to explore"
    ) {
        val testEvent = AloneMessageEvent(
            packageName = if (appName.contains("WhatsApp", ignoreCase = true)) "com.whatsapp" else "com.android.vending",
            applicationName = appName,
            senderName = sender,
            title = sender,
            messagePreview = preview,
            timestamp = System.currentTimeMillis(),
            notificationKey = "test_key_${System.currentTimeMillis()}"
        )
        val formattedAnnouncement = com.alone.notifications.engine.MessageAnnouncementFormatter.formatSingleMessage(
            event = testEvent,
            speakSenderName = true,
            speakContent = true
        )
        activateForMessage(testEvent, formattedAnnouncement, showUi = false)
    }
}
