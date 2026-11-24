package com.alone.stone.response

import com.alone.stone.intent.ConversationIntent

/**
 * Governs depth and length of responses (Section 14).
 * LEVEL_0: VERY_SHORT
 * LEVEL_1: SHORT
 * LEVEL_2: NORMAL
 * LEVEL_3: DETAILED
 * LEVEL_4: COMPREHENSIVE
 * LEVEL_5: DEEP_RESEARCH
 */
class DetailController {

    fun determineLevel(
        intent: ConversationIntent,
        currentLevel: DetailLevel,
        userQuery: String
    ): DetailLevel {
        val lower = userQuery.trim().lowercase().trimEnd('.', '!', '?', ' ')

        return when {
            lower == "make it short" || lower == "make it shorter" || lower == "briefly" -> DetailLevel.LEVEL_0
            lower.contains("simple") || lower.contains("simply") -> DetailLevel.LEVEL_1
            lower.contains("complete information") || lower.contains("all details") -> DetailLevel.LEVEL_4
            intent == ConversationIntent.RESEARCH_REQUEST -> DetailLevel.LEVEL_5
            intent.isExpansion -> {
                // Step up one or two levels (Section 14)
                when (currentLevel) {
                    DetailLevel.LEVEL_0 -> DetailLevel.LEVEL_2
                    DetailLevel.LEVEL_1 -> DetailLevel.LEVEL_3
                    DetailLevel.LEVEL_2 -> DetailLevel.LEVEL_3
                    DetailLevel.LEVEL_3 -> DetailLevel.LEVEL_4
                    DetailLevel.LEVEL_4 -> DetailLevel.LEVEL_4
                    DetailLevel.LEVEL_5 -> DetailLevel.LEVEL_5
                }
            }
            intent == ConversationIntent.NEW_QUESTION -> DetailLevel.LEVEL_1
            intent == ConversationIntent.FOLLOW_UP_QUESTION -> DetailLevel.LEVEL_2
            else -> DetailLevel.LEVEL_2
        }
    }
}

/**
 * Selects response mode based on user intent (Section 15).
 */
class ResponseModeController {

    fun selectMode(intent: ConversationIntent, query: String): ResponseMode {
        val lower = query.trim().lowercase()

        return when {
            intent == ConversationIntent.REQUEST_SHORTER -> ResponseMode.SUMMARY
            intent == ConversationIntent.REQUEST_SIMPLIFICATION -> ResponseMode.SIMPLIFIED
            intent == ConversationIntent.REQUEST_COMPARISON -> ResponseMode.COMPARISON
            intent == ConversationIntent.REQUEST_SUMMARY -> ResponseMode.SUMMARY
            intent == ConversationIntent.RESEARCH_REQUEST -> ResponseMode.RESEARCH
            intent.isExpansion -> ResponseMode.EXPANSION
            intent == ConversationIntent.CONTROL_REQUEST -> ResponseMode.ACTION_RESULT
            intent == ConversationIntent.REQUEST_CORRECTION -> ResponseMode.CORRECTION
            intent == ConversationIntent.REQUEST_CLARIFICATION -> ResponseMode.CLARIFICATION
            lower.contains("steps") || lower.contains("how to") -> ResponseMode.STEP_BY_STEP
            lower.contains("list") || lower.contains("points") -> ResponseMode.LIST
            else -> ResponseMode.DIRECT
        }
    }
}

/**
 * Prevents redundant repetition during expansions and follow-ups (Section 9).
 */
class AntiRepetitionEngine {

    /**
     * Filters candidate facts or details to remove those already communicated to the user.
     */
    fun filterNewFacts(
        candidateFacts: List<String>,
        previouslyCoveredFacts: Set<String>
    ): List<String> {
        val coveredLower = previouslyCoveredFacts.map { it.lowercase().trim() }.toSet()
        return candidateFacts.filter { candidate ->
            val cl = candidate.lowercase().trim()
            !coveredLower.any { cl.contains(it) || it.contains(cl) }
        }
    }

    /**
     * Determines whether an answer opening repeats the previous answer unnecessarily.
     */
    fun stripRepetitiveOpening(newAnswer: String, previousAnswer: String?): String {
        if (previousAnswer.isNullOrBlank()) return newAnswer
        val prevFirstSentence = previousAnswer.split(".").firstOrNull()?.trim() ?: return newAnswer
        if (newAnswer.startsWith(prevFirstSentence, ignoreCase = true)) {
            val remaining = newAnswer.substring(prevFirstSentence.length).trimStart('.', ' ', '\n')
            return if (remaining.isNotBlank()) remaining else newAnswer
        }
        return newAnswer
    }
}
