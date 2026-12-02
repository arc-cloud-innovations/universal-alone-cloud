package com.alone.stone.core

import android.content.Context
import android.util.Log
import com.alone.stone.control.ControlStoneBridge
import com.alone.stone.conversation.*
import com.alone.stone.intent.ClassifiedIntent
import com.alone.stone.intent.ConversationIntent
import com.alone.stone.intent.ConversationIntentEngine
import com.alone.stone.research.ResearchEngine
import com.alone.stone.response.DetailLevel
import com.alone.stone.response.ResponseGenerator
import com.alone.stone.response.ResponseMode
import com.alone.stone.response.ResponsePlan
import com.alone.stone.response.ResponsePlanner
import com.alone.stone.search.SearchEngine

data class StoneResponse(
    val text: String,
    val intent: ConversationIntent,
    val activeTopic: String?,
    val activeEntity: String?,
    val detailLevel: DetailLevel,
    val isSearch: Boolean,
    val isResearch: Boolean,
    val isControl: Boolean,
    val debugReport: String
)

/**
 * Master Context-Aware Intelligence Engine for Stone 1.0 (Section 1, 40, 44).
 * Coordinates multi-turn understanding, reference resolution, anti-repetition,
 * search, research, and Control Stone execution.
 */
class StoneCore(
    context: Context? = null,
    val conversationState: ConversationState = ConversationState(),
    private val entityTracker: EntityTracker = EntityTracker(),
    private val topicTracker: TopicTracker = TopicTracker(),
    private val intentEngine: ConversationIntentEngine = ConversationIntentEngine(),
    private val responsePlanner: ResponsePlanner = ResponsePlanner(),
    private val responseGenerator: ResponseGenerator = ResponseGenerator(),
    private val searchEngine: SearchEngine = SearchEngine(),
    private val researchEngine: ResearchEngine = ResearchEngine(),
    private val controlBridge: ControlStoneBridge = ControlStoneBridge(context),
    val memoryEngine: com.alone.brain.memory.MemoryEngine = com.alone.brain.memory.MemoryEngine(context)
) {
    private val nexusEngine: StoneNexusEngine? = context?.let { StoneNexusEngine(it, researchEngine, searchEngine) }

    companion object {
        private const val TAG = "StoneCore"
        var isDebugMode: Boolean = true
    }

    /**
     * Executes the complete multi-step contextual intelligence pipeline.
     */
    suspend fun processMessage(userMessage: String): StoneResponse {
        val trimmed = userMessage.trim()
        if (trimmed.isBlank()) {
            return StoneResponse(
                text = "How can I help you today?",
                intent = ConversationIntent.UNKNOWN,
                activeTopic = null,
                activeEntity = null,
                detailLevel = DetailLevel.LEVEL_1,
                isSearch = false,
                isResearch = false,
                isControl = false,
                debugReport = "Blank input"
            )
        }

        // 0. Explicit Memory Commands ("Remember that...", "Forget that...", "What is my project called?")
        val explicitMemory = memoryEngine.handleExplicitCommand(trimmed)
        if (explicitMemory != null) {
            val responseText = explicitMemory
            conversationState.recordTurn(
                user = trimmed,
                assistant = responseText,
                intent = ConversationIntent.UNKNOWN,
                mode = com.alone.stone.response.ResponseMode.DIRECT,
                facts = listOf(responseText)
            )
            return StoneResponse(
                text = responseText,
                intent = ConversationIntent.UNKNOWN,
                activeTopic = conversationState.activeTopic,
                activeEntity = conversationState.activeEntity?.name,
                detailLevel = DetailLevel.LEVEL_1,
                isSearch = false,
                isResearch = false,
                isControl = false,
                debugReport = "Memory Command Executed"
            )
        }

        // 0b. Conversational Resume / "What were we talking about?" (Section 52, 53)
        val lowerResume = trimmed.lowercase().trimEnd('.', '!', '?', ' ')
        if (lowerResume == "what were we talking about" || lowerResume.startsWith("what were we talking about") ||
            lowerResume == "what did we discuss" || lowerResume == "what was our last discussion" || lowerResume == "where did we stop"
        ) {
            val pastTopic = topicTracker.currentTopic ?: conversationState.activeTopic
            val text = if (!pastTopic.isNullOrBlank()) {
                "We were discussing $pastTopic."
            } else {
                "We just started our conversation. How can I assist you?"
            }
            conversationState.recordTurn(
                user = trimmed,
                assistant = text,
                intent = ConversationIntent.FOLLOW_UP_QUESTION,
                mode = com.alone.stone.response.ResponseMode.DIRECT,
                facts = listOf(text)
            )
            return StoneResponse(
                text = text,
                intent = ConversationIntent.FOLLOW_UP_QUESTION,
                activeTopic = pastTopic,
                activeEntity = conversationState.activeEntity?.name,
                detailLevel = DetailLevel.LEVEL_1,
                isSearch = false,
                isResearch = false,
                isControl = false,
                debugReport = "Conversation resume inquiry"
            )
        }

        if (lowerResume.startsWith("continue our discussion about ") || lowerResume.startsWith("continue where we stopped") ||
            lowerResume.startsWith("continue our discussion")
        ) {
            val rawTarget = if (lowerResume.contains("about ")) trimmed.substringAfter("about ").trimEnd('.', '!', '?') else conversationState.activeTopic ?: "our previous discussion"
            val target = rawTarget.removePrefix("the ").removePrefix("The ").trim()
            val canonicalTopic = when {
                target.contains("google ceo", ignoreCase = true) || target.contains("ceo of google", ignoreCase = true) -> "Google CEO"
                target.contains("apple ceo", ignoreCase = true) || target.contains("ceo of apple", ignoreCase = true) -> "Apple CEO"
                target.contains("microsoft ceo", ignoreCase = true) || target.contains("ceo of microsoft", ignoreCase = true) -> "Microsoft CEO"
                else -> target
            }
            topicTracker.transitionTo(canonicalTopic, isRelated = false)
            conversationState.activeTopic = canonicalTopic
            val text = "Continuing our discussion about $canonicalTopic. What would you like to know further?"
            conversationState.recordTurn(
                user = trimmed,
                assistant = text,
                intent = ConversationIntent.FOLLOW_UP_QUESTION,
                mode = com.alone.stone.response.ResponseMode.DIRECT,
                facts = listOf(text)
            )
            return StoneResponse(
                text = text,
                intent = ConversationIntent.FOLLOW_UP_QUESTION,
                activeTopic = canonicalTopic,
                activeEntity = conversationState.activeEntity?.name,
                detailLevel = DetailLevel.LEVEL_2,
                isSearch = false,
                isResearch = false,
                isControl = false,
                debugReport = "Conversation continuation"
            )
        }

        // 1. Entity Extraction from prior context & current message
        entityTracker.extractFromTurn(trimmed, conversationState.turnNumber + 1)
        val entities = entityTracker.getEntities()

        // 2. Multi-turn Intent Analysis & Reference Resolution
        val classified = intentEngine.analyze(trimmed, conversationState, entities)

        // 3. Topic Tracking & Topic Stack Maintenance
        when (classified.intent) {
            ConversationIntent.NEW_QUESTION -> {
                val newTopic = extractTopicName(trimmed, classified)
                topicTracker.transitionTo(newTopic, isRelated = false)
                conversationState.activeTopic = newTopic
                conversationState.activeSubtopic = null
                entityTracker.setActive(newTopic)
                conversationState.activeEntity = entityTracker.activeEntity
            }
            ConversationIntent.TOPIC_CHANGE, ConversationIntent.RELATED_TOPIC_CHANGE -> {
                val newTopic = classified.topic ?: extractTopicName(trimmed, classified)
                topicTracker.transitionTo(newTopic, isRelated = classified.intent == ConversationIntent.RELATED_TOPIC_CHANGE)
                conversationState.activeTopic = newTopic
                conversationState.activeSubtopic = null
                entityTracker.setActive(newTopic)
                conversationState.activeEntity = entityTracker.activeEntity
            }
            ConversationIntent.RETURN_TO_PREVIOUS_TOPIC -> {
                val restored = topicTracker.returnToPrevious()
                if (restored != null) {
                    conversationState.activeTopic = restored
                    entityTracker.setActive(restored)
                    conversationState.activeEntity = entityTracker.activeEntity
                }
            }
            ConversationIntent.FOLLOW_UP_QUESTION -> {
                if (classified.resolvedReference?.resolvedEntity != null) {
                    entityTracker.setActive(classified.resolvedReference.resolvedEntity)
                    conversationState.activeEntity = entityTracker.activeEntity
                }
                if (classified.subtopic != null) {
                    conversationState.activeSubtopic = classified.subtopic
                }
            }
            ConversationIntent.EXPAND_PREVIOUS_ANSWER -> {
                // Keep existing activeTopic and activeEntity
            }
            else -> {}
        }

        // Synchronize active topic & entity with state
        if (conversationState.activeTopic == null) {
            conversationState.activeTopic = topicTracker.currentTopic ?: classified.topic
        }
        if (conversationState.activeEntity == null) {
            conversationState.activeEntity = entityTracker.activeEntity
        }

        // 4. Response Planning
        val plan = responsePlanner.plan(classified, conversationState, trimmed)

        // 5. Execution Decision: Knowledge vs. Search vs. Research vs. Control Stone
        var responseText: String
        var coveredFacts: List<String> = emptyList()

        when {
            // STONE Nexus 1.0 (Autonomous Cross-Device Planning & Execution via Existing Connection)
            nexusEngine != null && nexusEngine.isNexusCrossDeviceTask(trimmed) -> {
                val nexusResult = nexusEngine.executeTask(trimmed, conversationState)
                responseText = nexusResult.toUserFacingMessage()
                coveredFacts = listOf(nexusResult.summary)
            }

            // Control Stone (Android / App / Device actions)
            classified.requiresControl -> {
                val result = controlBridge.executeTask(trimmed, conversationState.activeEntity, conversationState.activeTopic)
                responseText = result.actionText
            }

            // Research Engine (Deep Multi-source analysis)
            classified.requiresResearch -> {
                val report = researchEngine.research(
                    topic = conversationState.activeTopic ?: trimmed,
                    state = conversationState,
                    activeEntity = conversationState.activeEntity,
                    isFollowUpExpansion = classified.intent.isExpansion
                )
                responseText = report.toMarkdown()
                coveredFacts = report.verifiedClaims
            }

            // Search Engine (Current / Verified external information)
            classified.requiresSearch -> {
                val (searchQuery, sources) = searchEngine.search(
                    userQuery = classified.rewrittenQuery,
                    activeEntity = conversationState.activeEntity,
                    activeTopic = conversationState.activeTopic
                )
                conversationState.lastSearchQuery = searchQuery
                conversationState.lastSources.clear()
                conversationState.lastSources.addAll(sources)

                responseText = responseGenerator.generateDirectAnswer(
                    topic = conversationState.activeTopic ?: classified.topic ?: trimmed,
                    subtopic = conversationState.activeSubtopic ?: classified.subtopic,
                    detailLevel = plan.detailLevel,
                    isSearch = true,
                    sources = sources
                )
            }

            // Expansion of previous answer (Anti-repetition)
            plan.mode == ResponseMode.EXPANSION -> {
                val (expanded, facts) = responseGenerator.generateExpansion(
                    topic = conversationState.activeTopic ?: "General",
                    state = conversationState,
                    detailLevel = plan.detailLevel
                )
                responseText = expanded
                coveredFacts = facts
            }

            // Compression / Summarization / Simplification
            plan.mode == ResponseMode.SUMMARY || plan.mode == ResponseMode.SIMPLIFIED -> {
                responseText = responseGenerator.generateCompression(
                    originalText = conversationState.previousAssistantMessage ?: "",
                    mode = plan.mode
                )
            }

            // Comparison
            plan.mode == ResponseMode.COMPARISON -> {
                val entityA = conversationState.activeEntity?.name ?: "Current Topic"
                val entityB = extractComparisonTarget(trimmed, entityA)
                responseText = responseGenerator.generateComparison(entityA, entityB, plan.detailLevel)
            }

            // Default Knowledge / Direct Answer
            else -> {
                responseText = responseGenerator.generateDirectAnswer(
                    topic = conversationState.activeTopic ?: classified.topic ?: trimmed,
                    subtopic = conversationState.activeSubtopic ?: classified.subtopic,
                    detailLevel = plan.detailLevel
                )
                coveredFacts = listOf(responseText)
            }
        }

        // 6. Update Structured Conversation State
        conversationState.recordTurn(
            user = trimmed,
            assistant = responseText,
            intent = classified.intent,
            mode = plan.mode,
            facts = coveredFacts
        )
        conversationState.previousDetailLevel = plan.detailLevel

        // Track entities introduced in assistant response (e.g., "Sundar Pichai", "Tim Cook")
        entityTracker.extractFromTurn(responseText, conversationState.turnNumber)
        val person = entityTracker.findByType(EntityType.PERSON).maxByOrNull { it.lastMentionTurn }
        if (person != null && (conversationState.activeEntity == null || conversationState.activeEntity?.type != EntityType.PERSON)) {
            conversationState.activeEntity = person
            entityTracker.setActive(person.name)
        }

        // Asynchronously analyze turn for long-term memory extraction (Section 16, 41)
        memoryEngine.analyzeAndPersistTurn(
            userMessage = trimmed,
            assistantResponse = responseText,
            conversationId = conversationState.conversationId
        )

        // 7. Structured Debug Log (Section 39)
        val debugReport = buildDebugReport(trimmed, classified, plan)
        if (isDebugMode) {
            Log.d(TAG, debugReport)
        }

        return StoneResponse(
            text = responseText,
            intent = classified.intent,
            activeTopic = conversationState.activeTopic,
            activeEntity = conversationState.activeEntity?.name,
            detailLevel = plan.detailLevel,
            isSearch = classified.requiresSearch,
            isResearch = classified.requiresResearch,
            isControl = classified.requiresControl,
            debugReport = debugReport
        )
    }

    private fun extractTopicName(message: String, classified: ClassifiedIntent): String {
        val lower = message.trim().lowercase()
        return when {
            lower.contains("google ceo") || lower.contains("ceo of google") -> "Google CEO"
            lower.contains("apple ceo") || lower.contains("ceo of apple") -> "Apple CEO"
            lower.contains("microsoft ceo") || lower.contains("ceo of microsoft") -> "Microsoft CEO"
            lower.contains("sundar pichai") -> "Sundar Pichai"
            lower.contains("tim cook") -> "Tim Cook"
            lower.contains("satya nadella") -> "Satya Nadella"
            lower.contains("recursion") -> "Recursion"
            else -> classified.topic ?: message.trim().take(40)
        }
    }

    private fun extractComparisonTarget(message: String, entityA: String): String {
        val match = Regex("(?i)compare\\s+(?:him|her|it|them)?\\s*(?:with|to|and)\\s+(?:the\\s+)?([^.?]+)").find(message)
        return match?.groupValues?.get(1)?.trim() ?: if (entityA.contains("Apple", ignoreCase = true) || entityA.contains("Cook", ignoreCase = true)) "Google CEO" else "Apple CEO"
    }

    private fun buildDebugReport(
        userMessage: String,
        classified: ClassifiedIntent,
        plan: ResponsePlan
    ): String {
        return """
========================================
CURRENT MESSAGE:
$userMessage

DETECTED INTENT:
${classified.intent}

ACTIVE TOPIC:
${conversationState.activeTopic}

ACTIVE ENTITY:
${conversationState.activeEntity?.name}

DETAIL LEVEL:
${plan.detailLevel.numericLevel}

REFERENCE RESOLUTION:
${classified.resolvedReference?.resolvedEntity ?: "None"}

SEARCH:
${classified.requiresSearch}

RESEARCH:
${classified.requiresResearch}

CONTROL:
${classified.requiresControl}
========================================
""".trim()
    }
}
