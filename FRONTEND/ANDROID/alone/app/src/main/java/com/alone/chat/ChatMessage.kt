package com.alone.chat

import java.util.UUID

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
    TOOL,
    THINKING,
    ERROR
}

enum class MessageStatus {
    SENDING,
    STREAMING,
    SUCCESS,
    ERROR,
    CANCELLED
}

data class ToolCallInfo(
    val id: String = UUID.randomUUID().toString(),
    val tool: String,
    val arguments: Map<String, Any?> = emptyMap(),
    val result: String? = null,
    val isExecuting: Boolean = false,
    val isVerified: Boolean = false
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val role: MessageRole,
    val content: String,
    val status: MessageStatus = MessageStatus.SUCCESS,
    val timestamp: Long = System.currentTimeMillis(),
    val model: String? = null,
    val attachments: List<ChatAttachment> = emptyList(),
    val toolCalls: List<ToolCallInfo> = emptyList(),
    val citations: List<String> = emptyList(),
    val errorMessage: String? = null,
    val thinkingSteps: List<String> = emptyList(),
    val durationSeconds: Int = 0
)
