package com.alone.naturallanguage.models

import java.util.UUID

enum class MessageSource {
    VOICE,
    TEXT,
    NOTIFICATION,
    EXTERNAL
}

/**
 * Structured user input model supporting voice, text, notifications, and external inputs.
 */
data class UserMessage(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val source: MessageSource = MessageSource.VOICE,
    val language: String? = "en",
    val conversationId: String = ""
)
