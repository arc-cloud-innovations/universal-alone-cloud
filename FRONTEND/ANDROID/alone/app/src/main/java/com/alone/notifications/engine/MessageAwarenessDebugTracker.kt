package com.alone.notifications.engine

import com.alone.notifications.model.MessageAwarenessDebugInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Diagnostic in-memory tracker for developer/debug status of the
 * ALONE Background Message Awareness feature.
 *
 * NOTE: Never stores raw private message bodies.
 */
object MessageAwarenessDebugTracker {

    private val _debugInfo = MutableStateFlow(MessageAwarenessDebugInfo())
    val debugInfo: StateFlow<MessageAwarenessDebugInfo> = _debugInfo.asStateFlow()

    fun recordEvent(
        packageName: String,
        applicationName: String,
        sender: String?,
        wasProcessed: Boolean,
        wasActivated: Boolean,
        statusOrReason: String,
        announcement: String = ""
    ) {
        val sanitizedSender = when {
            sender.isNullOrBlank() -> "None"
            sender.length <= 2 -> "***"
            else -> "${sender.first()}***${sender.last()}"
        }

        _debugInfo.value = MessageAwarenessDebugInfo(
            timestamp = System.currentTimeMillis(),
            packageName = packageName,
            applicationName = applicationName,
            senderMasked = sanitizedSender,
            wasProcessed = wasProcessed,
            wasActivated = wasActivated,
            statusOrReason = statusOrReason,
            announcement = announcement
        )
    }
}
