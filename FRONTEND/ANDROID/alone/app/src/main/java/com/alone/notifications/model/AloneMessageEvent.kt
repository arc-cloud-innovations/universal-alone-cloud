package com.alone.notifications.model

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput

/**
 * Encapsulates an incoming message notification event exposed by the Android OS.
 *
 * PRIVACY & BOUNDARY GUARANTEES:
 * - Contains ONLY data exposed by Android through the Notification API.
 * - Does NOT access, read, or poll the private database or files of any third-party app.
 * - Sensitive message body is kept in-memory only and never logged or persisted.
 */
data class AloneMessageEvent(
    val packageName: String,
    val applicationName: String?,
    val senderName: String?,
    val title: String?,
    val messagePreview: String?,
    val timestamp: Long,
    val notificationKey: String,
    val notificationId: Int = 0,
    val isGroupMessage: Boolean = false,
    val isConversation: Boolean = false,
    val contentIntent: PendingIntent? = null,
    val directReplyAction: Notification.Action? = null,
    val directReplyRemoteInput: RemoteInput? = null
) {
    /**
     * Display label for the sender (or app name fallback).
     */
    val effectiveSender: String
        get() = senderName?.takeIf { it.isNotBlank() }
            ?: title?.takeIf { it.isNotBlank() }
            ?: applicationName
            ?: "Someone"

    /**
     * Sanitized summary for logging without revealing private content.
     */
    fun toSanitizedLog(): String =
        "AloneMessageEvent(pkg=$packageName, app=$applicationName, hasSender=${!senderName.isNullOrBlank()}, hasPreview=${!messagePreview.isNullOrBlank()}, isGroup=$isGroupMessage, time=$timestamp)"
}

/**
 * Diagnostic record for developer/debug state display.
 */
data class MessageAwarenessDebugInfo(
    val timestamp: Long = System.currentTimeMillis(),
    val packageName: String = "None",
    val applicationName: String = "None",
    val senderMasked: String = "None",
    val wasProcessed: Boolean = false,
    val wasActivated: Boolean = false,
    val statusOrReason: String = "Idle",
    val announcement: String = ""
)
