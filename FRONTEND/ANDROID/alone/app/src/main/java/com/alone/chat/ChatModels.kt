package com.alone.chat

import java.util.UUID

data class ChatAttachment(
    val id: String = UUID.randomUUID().toString(),
    val type: AttachmentType,
    val name: String,
    val uriString: String? = null,
    val sizeBytes: Long = 0L,
    val extractedText: String? = null
) {
    enum class AttachmentType {
        IMAGE,
        DOCUMENT,
        AUDIO,
        FILE
    }
}

data class ChatConversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Chat",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val summary: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val activeModel: String? = null,
    val activeTopic: String? = null,
    val projectId: String? = null
)

enum class ModelRole {
    GENERAL_CHAT,
    REASONING,
    CODING,
    FAST_RESPONSE,
    SUMMARIZATION,
    VISION,
    EMBEDDING
}

data class OllamaModel(
    val name: String,
    val modifiedAt: String? = null,
    val sizeBytes: Long = 0L,
    val digest: String? = null,
    val family: String? = null,
    val capabilities: Set<ModelRole> = setOf(ModelRole.GENERAL_CHAT)
)

enum class OllamaHealth {
    OLLAMA_AVAILABLE,
    OLLAMA_UNAVAILABLE,
    MODEL_NOT_FOUND,
    MODEL_LOADING,
    MODEL_BUSY,
    REQUEST_FAILED
}

sealed class StreamEvent {
    object Start : StreamEvent()
    data class Token(val token: String, val accumulated: String) : StreamEvent()
    data class Thinking(val message: String) : StreamEvent()
    data class ToolCall(val tool: String, val arguments: Map<String, Any?>) : StreamEvent()
    data class ToolResult(val tool: String, val result: String, val verified: Boolean) : StreamEvent()
    data class Complete(val fullText: String, val evalTokens: Int? = null) : StreamEvent()
    data class Error(val message: String, val cause: Throwable? = null) : StreamEvent()
    object Cancelled : StreamEvent()
}
