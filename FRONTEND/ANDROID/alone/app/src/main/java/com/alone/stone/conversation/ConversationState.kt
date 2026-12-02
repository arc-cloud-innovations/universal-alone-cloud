package com.alone.stone.conversation

import com.alone.stone.intent.ConversationIntent
import com.alone.stone.response.DetailLevel
import com.alone.stone.response.ResponseMode

data class SourceItem(
    val title: String,
    val url: String,
    val sourceType: String = "web",
    val content: String = "",
    val relevance: Float = 1.0f
)

data class EvidenceItem(
    val claim: String,
    val source: String,
    val sourceUrl: String,
    val sourceTitle: String,
    val retrievedAt: Long = System.currentTimeMillis(),
    val sourceType: String = "web",
    val confidence: Float = 1.0f,
    val supportingText: String = ""
)

data class ConversationTurn(
    val turnIndex: Int,
    val userMessage: String,
    val assistantResponse: String,
    val intent: ConversationIntent,
    val timestamp: Long = System.currentTimeMillis(),
    val coveredFacts: List<String> = emptyList(),
    val activeEntityName: String? = null,
    val activeTopic: String? = null
)

/**
 * Explicit, structured conversation state maintained across multi-turn dialogues in Stone 1.0.
 */
data class ConversationState(
    var conversationId: String = "conv_default",
    var turnNumber: Int = 0,
    var activeTopic: String? = null,
    var activeSubtopic: String? = null,
    var activeEntity: TrackedEntity? = null,
    val activeEntities: MutableList<TrackedEntity> = mutableListOf(),
    var previousUserMessage: String? = null,
    var previousAssistantMessage: String? = null,
    var previousIntent: ConversationIntent? = null,
    var previousResponseMode: ResponseMode? = null,
    var previousDetailLevel: DetailLevel = DetailLevel.LEVEL_2,
    var userRequestedDetail: String? = null,
    var conversationSummary: String? = null,
    val recentTurns: MutableList<ConversationTurn> = mutableListOf(),
    val referencedEntities: MutableList<TrackedEntity> = mutableListOf(),
    val pendingQuestions: MutableList<String> = mutableListOf(),
    var lastSearchQuery: String? = null,
    var lastResearchQuery: String? = null,
    val lastSources: MutableList<SourceItem> = mutableListOf(),
    val lastEvidence: MutableList<EvidenceItem> = mutableListOf(),
    var lastControlTask: String? = null,
    val previouslyCoveredFacts: MutableSet<String> = mutableSetOf(),
    val previouslyCoveredTopics: MutableSet<String> = mutableSetOf(),
    val previouslyProvidedExamples: MutableSet<String> = mutableSetOf()
) {
    fun addEntity(entity: TrackedEntity) {
        val existing = activeEntities.indexOfFirst { it.name.equals(entity.name, ignoreCase = true) }
        if (existing >= 0) {
            val old = activeEntities[existing]
            old.lastMentionTurn = turnNumber
            old.importance += 0.2f
            activeEntities[existing] = old
            if (activeEntity?.name.equals(entity.name, ignoreCase = true)) {
                activeEntity = old
            }
        } else {
            activeEntities.add(entity)
            if (activeEntity == null || entity.importance >= (activeEntity?.importance ?: 0f)) {
                activeEntity = entity
            }
        }
    }

    fun findEntity(nameOrAlias: String): TrackedEntity? {
        val q = nameOrAlias.trim().lowercase()
        return activeEntities.firstOrNull { it.matches(q) }
    }

    fun recordTurn(
        user: String,
        assistant: String,
        intent: ConversationIntent,
        mode: ResponseMode,
        facts: List<String> = emptyList()
    ) {
        turnNumber++
        previousUserMessage = user
        previousAssistantMessage = assistant
        previousIntent = intent
        previousResponseMode = mode
        previouslyCoveredFacts.addAll(facts)
        activeTopic?.let { previouslyCoveredTopics.add(it) }

        val turn = ConversationTurn(
            turnIndex = turnNumber,
            userMessage = user,
            assistantResponse = assistant,
            intent = intent,
            coveredFacts = facts,
            activeEntityName = activeEntity?.name,
            activeTopic = activeTopic
        )
        recentTurns.add(turn)
        if (recentTurns.size > 10) {
            recentTurns.removeAt(0)
        }
    }

    fun clearTopic() {
        activeTopic = null
        activeSubtopic = null
    }
}
