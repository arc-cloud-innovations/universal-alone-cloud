package com.alone.ui.chat

import com.alone.assistant.results.AssistantResult

/**
 * Represents a single message in the ALONE conversational chat.
 */
data class ChatMessage(
    val id: String = System.currentTimeMillis().toString(),
    val type: MessageType,
    val text: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    // Website card fields
    val websiteTitle: String? = null,
    val websiteUrl: String? = null,
    val websiteDomain: String? = null,
    // Rich Assistant Result Card field
    val result: AssistantResult? = null,
    // Web Search Citations
    val citations: List<String> = emptyList(),
    // Generated or Attached Image URL
    val imageUrl: String? = null,
    // Active Chat Mode tag
    val mode: String? = null
) {
    enum class MessageType {
        USER,
        ASSISTANT,
        STREAMING,
        IMAGE_RESPONSE,
        WEBSITE_CARD,
        RESULT_CARD,
        LOADING
    }

    companion object {
        fun userMessage(text: String, imageUrl: String? = null) = ChatMessage(
            type = MessageType.USER,
            text = text,
            imageUrl = imageUrl
        )

        fun assistantMessage(
            text: String,
            id: String = System.currentTimeMillis().toString(),
            citations: List<String> = emptyList(),
            mode: String? = null
        ) = ChatMessage(
            id = id,
            type = MessageType.ASSISTANT,
            text = text,
            citations = citations,
            mode = mode
        )

        fun streamingMessage(
            initialText: String = "",
            id: String = System.currentTimeMillis().toString(),
            mode: String? = null
        ) = ChatMessage(
            id = id,
            type = MessageType.STREAMING,
            text = initialText,
            mode = mode
        )

        fun imageMessage(
            imageUrl: String,
            prompt: String,
            id: String = System.currentTimeMillis().toString()
        ) = ChatMessage(
            id = id,
            type = MessageType.IMAGE_RESPONSE,
            text = prompt,
            imageUrl = imageUrl
        )

        fun resultCard(result: AssistantResult) = ChatMessage(
            type = MessageType.RESULT_CARD,
            text = result.summary.ifBlank { result.title },
            result = result
        )

        fun websiteCard(title: String, url: String, domain: String) = ChatMessage(
            type = MessageType.WEBSITE_CARD,
            text = "Opening $title",
            websiteTitle = title,
            websiteUrl = url,
            websiteDomain = domain
        )

        fun loading() = ChatMessage(
            type = MessageType.LOADING,
            text = ""
        )
    }
}
