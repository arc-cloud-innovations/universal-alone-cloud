package com.alone.stone.intent

import com.alone.stone.conversation.ConversationState
import com.alone.stone.conversation.TrackedEntity

class ExpansionDetector {
    private val expansionPhrases = listOf(
        "tell me more",
        "give me more information",
        "i need more information",
        "explain more",
        "go deeper",
        "more details",
        "can you explain this further",
        "explain this further",
        "continue",
        "what else",
        "anything else",
        "give me additional information",
        "additional information",
        "elaborate",
        "can you elaborate",
        "give me complete information",
        "complete information",
        "full details",
        "in-depth information",
        "deep dive"
    )

    fun isExpansion(message: String): Boolean {
        val lower = message.trim().lowercase()
        if (expansionPhrases.any { lower == it || lower.startsWith("$it ") || lower.endsWith(" $it") || lower.contains(it) }) {
            return true
        }
        return false
    }
}

class FollowUpDetector {
    private val followUpPatterns = listOf(
        Regex("(?i)\\b(?:where|when|why|how|what)\\s+(?:was|is|did|does)\\s+(?:he|she|it|they)\\b"),
        Regex("(?i)\\bwhat\\s+about\\s+(?:his|her|its|their|the)\\b"),
        Regex("(?i)\\bhow\\s+old\\s+is\\s+(?:he|she)\\b"),
        Regex("(?i)\\bwhat\\s+is\\s+(?:his|her|its|their)\\s+(?:salary|education|career|net\\s+worth|role|age|birthday|born)\\b"),
        Regex("(?i)\\bhow\\s+did\\s+(?:he|she)\\s+become\\b"),
        Regex("(?i)\\bwhere\\s+(?:was\\s+he|was\\s+she|was\\s+it)\\s+born\\b"),
        Regex("(?i)\\bhis\\s+education\\b"),
        Regex("(?i)\\bhis\\s+career\\b"),
        Regex("(?i)\\bwhat\\s+about\\s+his\\b")
    )

    fun isFollowUp(message: String, state: ConversationState): Boolean {
        if (state.activeEntity == null && state.activeTopic == null) return false
        val trimmed = message.trim()
        return followUpPatterns.any { it.containsMatchIn(trimmed) }
    }
}

class TopicChangeDetector {
    fun isTopicChange(message: String, state: ConversationState): Pair<Boolean, Boolean> {
        val lower = message.trim().lowercase()

        // Follow-ups regarding current entity/person ("What about his education?", "What about her career?") are NOT topic changes
        if (lower.matches(Regex("^(?:what|how)\\s+about\\s+(?:his|her|its|their|him|them|he|she)\\b.*"))) {
            return false to false
        }

        // Related topic: "What about Apple?", "Now what about Microsoft?"
        val isRelated = lower.startsWith("what about ") || lower.startsWith("how about ") || lower.startsWith("now tell me about ")
        if (isRelated) {
            return true to true // (isTopicChange = true, isRelated = true)
        }

        // Explicit new topic introduction
        if (lower.startsWith("let's talk about ") || lower.startsWith("switch to ") || lower.startsWith("change topic to ")) {
            return true to false
        }

        return false to false
    }
}

class ClarificationDetector {
    fun isClarificationOrCorrection(message: String): ConversationIntent? {
        val lower = message.trim().lowercase()
        if (lower.startsWith("no, ") || lower.startsWith("actually, ") || lower.contains("i meant ") || lower.contains("that's incorrect")) {
            return ConversationIntent.REQUEST_CORRECTION
        }
        if (lower.contains("which one") || lower.contains("do you mean") || lower.contains("clarify")) {
            return ConversationIntent.REQUEST_CLARIFICATION
        }
        return null
    }
}
