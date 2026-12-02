package com.alone.stone.conversation

import com.alone.stone.intent.ConversationIntent
import com.alone.stone.response.DetailLevel

/**
 * Layer 2: Compact, structured conversation summary.
 */
data class StructuredConversationSummary(
    val mainTopic: String?,
    val discussionPoints: List<String> = emptyList(),
    val importantEntities: List<String> = emptyList(),
    val currentUserDesire: String? = null
) {
    fun toDisplayText(): String {
        val sb = StringBuilder()
        mainTopic?.let { sb.append("Topic: $it\n") }
        if (discussionPoints.isNotEmpty()) {
            sb.append("Discussion: ${discussionPoints.joinToString(", ")}\n")
        }
        if (importantEntities.isNotEmpty()) {
            sb.append("Important entities: ${importantEntities.joinToString(", ")}\n")
        }
        currentUserDesire?.let { sb.append("User currently wants: $it\n") }
        return sb.toString().trim()
    }
}

/**
 * Three-level conversational memory hierarchy for Stone 1.0 (Section 4).
 * Layer 1 — Immediate Context (Latest 3-5 turns)
 * Layer 2 — Structured Conversation Summary
 * Layer 3 — Active Context (Active Topic, Active Entity, Last Question/Answer/Intent)
 */
class ConversationMemory(
    val state: ConversationState = ConversationState()
) {
    private var structuredSummary: StructuredConversationSummary? = null

    // Layer 1: Immediate Context
    fun getImmediateTurns(count: Int = 4): List<ConversationTurn> {
        return state.recentTurns.takeLast(count)
    }

    // Layer 2: Conversation Summary
    fun getSummary(): String {
        return structuredSummary?.toDisplayText()
            ?: state.conversationSummary
            ?: generateStructuredSummary().toDisplayText()
    }

    fun updateSummary(summary: StructuredConversationSummary) {
        structuredSummary = summary
        state.conversationSummary = summary.toDisplayText()
    }

    fun generateStructuredSummary(): StructuredConversationSummary {
        val points = state.recentTurns.map { it.intent.name.replace("_", " ").lowercase() }.distinct()
        val entities = state.activeEntities.map { it.name }.distinct()
        val summary = StructuredConversationSummary(
            mainTopic = state.activeTopic ?: state.activeEntity?.name ?: "General Inquiries",
            discussionPoints = points,
            importantEntities = entities,
            currentUserDesire = state.previousUserMessage
        )
        structuredSummary = summary
        state.conversationSummary = summary.toDisplayText()
        return summary
    }

    // Layer 3: Active Context
    data class ActiveContext(
        val activeTopic: String?,
        val activeEntity: TrackedEntity?,
        val activeSubtopic: String?,
        val lastQuestion: String?,
        val lastAnswer: String?,
        val lastIntent: ConversationIntent?,
        val lastDetailLevel: DetailLevel
    )

    fun getActiveContext(): ActiveContext {
        return ActiveContext(
            activeTopic = state.activeTopic,
            activeEntity = state.activeEntity,
            activeSubtopic = state.activeSubtopic,
            lastQuestion = state.previousUserMessage,
            lastAnswer = state.previousAssistantMessage,
            lastIntent = state.previousIntent,
            lastDetailLevel = state.previousDetailLevel
        )
    }
}
