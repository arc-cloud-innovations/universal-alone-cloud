package com.alone.stone.intent

/**
 * Fundamental Conversation Intents recognized by Stone 1.0.
 */
enum class ConversationIntent {
    NEW_QUESTION,
    FOLLOW_UP_QUESTION,
    EXPAND_PREVIOUS_ANSWER,
    REQUEST_MORE_INFORMATION,
    REQUEST_MORE_DETAIL,
    REQUEST_DEEPER_EXPLANATION,
    REQUEST_SUMMARY,
    REQUEST_SHORTER,
    REQUEST_SIMPLIFICATION,
    REQUEST_REWRITE,
    REQUEST_CORRECTION,
    REQUEST_CLARIFICATION,
    REQUEST_COMPARISON,
    REQUEST_EXAMPLE,
    REQUEST_STEPS,
    REQUEST_LIST,
    TOPIC_CHANGE,
    RELATED_TOPIC_CHANGE,
    RETURN_TO_PREVIOUS_TOPIC,
    SEARCH_REQUEST,
    RESEARCH_REQUEST,
    CURRENT_INFORMATION_REQUEST,
    CONTROL_REQUEST,
    UNKNOWN;

    val isExpansion: Boolean
        get() = this in listOf(
            EXPAND_PREVIOUS_ANSWER,
            REQUEST_MORE_INFORMATION,
            REQUEST_MORE_DETAIL,
            REQUEST_DEEPER_EXPLANATION
        )

    val isCompression: Boolean
        get() = this in listOf(
            REQUEST_SUMMARY,
            REQUEST_SHORTER,
            REQUEST_SIMPLIFICATION
        )
}

enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW
}

data class IntentConfidence(
    val level: ConfidenceLevel,
    val score: Float
)
