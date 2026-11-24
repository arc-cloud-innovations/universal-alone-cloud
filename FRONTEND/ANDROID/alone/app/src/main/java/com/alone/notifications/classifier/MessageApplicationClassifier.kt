package com.alone.notifications.classifier

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import com.alone.notifications.model.AloneMessageEvent

/**
 * Classifies Android notifications to determine whether they represent a genuine,
 * new conversational message from a supported messaging application.
 *
 * FILTERING RULES:
 * - Detects Android Messages/SMS, WhatsApp, Telegram, Signal, Discord, Slack, etc.
 * - Detects standard Android MessagingStyle and Notification.CATEGORY_MESSAGE notifications.
 * - Rejects promotional, system status, download progress, group summary headers, and delivery reports.
 */
class MessageApplicationClassifier(private val context: Context) {

    companion object {
        private const val TAG = "Alone/MsgClassifier"

        /**
         * Known SMS / Android messaging package names.
         */
        val DEFAULT_SMS_PACKAGES = setOf(
            "com.google.android.apps.messaging", // Android Messages / Google Messages
            "com.android.mms",                   // AOSP MMS
            "com.samsung.android.messaging",     // Samsung Messages
            "com.oneplus.mms",                   // OnePlus SMS
            "com.miui.sms"                       // Xiaomi SMS
        )

        /**
         * Popular supported conversational messaging apps.
         */
        val SUPPORTED_MESSAGING_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "org.telegram.plus",
            "org.thoughtcrime.securesms",        // Signal
            "com.discord",
            "com.Slack",
            "com.facebook.orca",                 // Messenger
            "com.google.android.apps.dynamite",  // Google Chat
            "com.viber.voip",
            "com.skype.raider",
            "com.instagram.android",             // Instagram
            "com.snapchat.android",              // Snapchat
            "com.twitter.android",               // X / Twitter
            "com.google.android.gm",             // Gmail
            "com.microsoft.office.outlook",      // Outlook
            "com.truecaller"                     // Truecaller
        )

        /**
         * Internal system packages whose non-messaging background alerts should be ignored.
         */
        private val SYSTEM_INTERNAL_PACKAGES = setOf(
            "com.android.systemui",
            "com.samsung.android.app.smartcapture"
        )

        /**
         * Phrases indicating delivery reports, background tasks, or system activity
         * rather than an incoming message from another person.
         */
        private val SYSTEM_OR_RECEIPT_PHRASES = listOf(
            "message delivered",
            "sending message",
            "sending...",
            "backup in progress",
            "backing up",
            "checking for new messages",
            "waiting for network",
            "downloading",
            "uploading",
            "updating",
            "syncing"
        )

        /**
         * Promotional / spam phrases that should not trigger assistant voice announcements.
         */
        private val PROMOTIONAL_PHRASES = listOf(
            "offer expires",
            "% off",
            "exclusive deal",
            "limited time offer",
            "discount",
            "promo code",
            "sponsored",
            "buy now",
            "flash sale"
        )
    }

    /**
     * Determines whether the given StatusBarNotification represents an actionable new message event.
     * Returns the structured AloneMessageEvent if valid, or null if ignored.
     */
    fun classify(sbn: StatusBarNotification): AloneMessageEvent? {
        val packageName = sbn.packageName ?: return null

        // 1. Never inspect ALONE's own notifications
        if (packageName == context.packageName) {
            return null
        }

        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: Bundle()

        // 2. Ignore ongoing / persistent background services and progress notifications
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (isOngoing) {
            return null
        }

        val category = notification.category
        if (category == Notification.CATEGORY_PROGRESS) {
            return null
        }

        // Ignore internal system UI alerts
        if (SYSTEM_INTERNAL_PACKAGES.contains(packageName)) {
            return null
        }

        // 3. Ignore pure group summary headers that don't contain distinct message text
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

        // 4. Extract standard notification texts
        val title = extractTitle(extras)
        val text = extractText(extras)
        val sender = extractSender(extras, title)

        if (title.isNullOrBlank() && text.isNullOrBlank()) {
            return null
        }

        // 5. If it's a group summary without meaningful message content, ignore
        if (isGroupSummary && text.isNullOrBlank()) {
            return null
        }

        val combinedContent = "${title.orEmpty()} ${text.orEmpty()}".lowercase()

        // 6. Filter out delivery receipts, sync statuses, or background service notices
        if (SYSTEM_OR_RECEIPT_PHRASES.any { phrase -> combinedContent.contains(phrase) }) {
            Log.d(TAG, "Suppressed system/receipt notification from $packageName: $combinedContent")
            return null
        }

        // 7. Filter out promotional spam text
        if (PROMOTIONAL_PHRASES.any { phrase -> combinedContent.contains(phrase) }) {
            Log.d(TAG, "Suppressed promotional notification from $packageName: $combinedContent")
            return null
        }

        // 8. Determine if it is a conversational messaging event or a general application notification
        val isKnownSms = DEFAULT_SMS_PACKAGES.contains(packageName)
        val isKnownMessenger = SUPPORTED_MESSAGING_PACKAGES.contains(packageName)
        val isMessageCategory = category == Notification.CATEGORY_MESSAGE
        val isMessagingStyle = isMessagingStyleNotification(extras)

        val isConversation = isKnownSms || isKnownMessenger || isMessageCategory || isMessagingStyle

        // 9. Extract Direct Reply Action if available from Notification.Action items
        val (replyAction, remoteInput) = extractDirectReplyAction(notification)

        val appName = resolveApplicationName(packageName)
        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)

        return AloneMessageEvent(
            packageName = packageName,
            applicationName = appName,
            senderName = sender,
            title = title,
            messagePreview = text,
            timestamp = sbn.postTime,
            notificationKey = sbn.key ?: "${packageName}_${sbn.id}_${sbn.postTime}",
            notificationId = sbn.id,
            isGroupMessage = isGroup,
            isConversation = isMessagingStyle || isMessageCategory,
            contentIntent = notification.contentIntent,
            directReplyAction = replyAction,
            directReplyRemoteInput = remoteInput
        )
    }

    private fun extractTitle(extras: Bundle): String? {
        val titleSeq = extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
        return titleSeq?.toString()?.trim()
    }

    private fun extractText(extras: Bundle): String? {
        val textSeq = extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
        return textSeq?.toString()?.trim()
    }

    private fun extractSender(extras: Bundle, title: String?): String? {
        // In MessagingStyle, EXTRA_MESSAGING_PERSON carries the person object on Android P+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val person = extras.getParcelable<android.app.Person>(Notification.EXTRA_MESSAGING_PERSON)
            if (person != null && !person.name.isNullOrBlank()) {
                return person.name.toString()
            }
        }
        val personName = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        return if (!personName.isNullOrBlank()) personName else title
    }

    private fun isMessagingStyleNotification(extras: Bundle): Boolean {
        val template = extras.getString(Notification.EXTRA_TEMPLATE)
        if (template != null && template.contains("MessagingStyle")) {
            return true
        }
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        return messages != null && messages.isNotEmpty()
    }

    private fun extractDirectReplyAction(notification: Notification): Pair<Notification.Action?, android.app.RemoteInput?> {
        val actions = notification.actions ?: return Pair(null, null)
        for (action in actions) {
            val remoteInputs = action.remoteInputs
            if (!remoteInputs.isNullOrEmpty()) {
                for (input in remoteInputs) {
                    if (input.allowFreeFormInput) {
                        return Pair(action, input)
                    }
                }
            }
        }
        return Pair(null, null)
    }

    private fun resolveApplicationName(packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            when {
                DEFAULT_SMS_PACKAGES.contains(packageName) -> "Messages"
                packageName.contains("whatsapp") -> "WhatsApp"
                packageName.contains("telegram") -> "Telegram"
                packageName.contains("signal") -> "Signal"
                else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
        }
    }
}
