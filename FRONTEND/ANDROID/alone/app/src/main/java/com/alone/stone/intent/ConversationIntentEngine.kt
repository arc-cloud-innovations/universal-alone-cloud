package com.alone.stone.intent

import com.alone.stone.conversation.ConversationState
import com.alone.stone.conversation.ReferenceResolver
import com.alone.stone.conversation.ResolvedReference
import com.alone.stone.conversation.TrackedEntity
import com.alone.stone.response.DetailLevel
import com.alone.stone.response.ResponseMode

data class ClassifiedIntent(
    val intent: ConversationIntent,
    val confidence: IntentConfidence,
    val topic: String?,
    val subtopic: String?,
    val resolvedReference: ResolvedReference?,
    val responseMode: ResponseMode,
    val detailLevel: DetailLevel,
    val requiresSearch: Boolean,
    val requiresResearch: Boolean,
    val requiresControl: Boolean,
    val rewrittenQuery: String
)

/**
 * Context Intent Engine for Stone 1.0.
 * Analyzes current user message in relation to conversation state, resolving multi-turn meaning.
 */
class ConversationIntentEngine(
    private val expansionDetector: ExpansionDetector = ExpansionDetector(),
    private val followUpDetector: FollowUpDetector = FollowUpDetector(),
    private val topicChangeDetector: TopicChangeDetector = TopicChangeDetector(),
    private val clarificationDetector: ClarificationDetector = ClarificationDetector(),
    private val referenceResolver: ReferenceResolver = ReferenceResolver()
) {

    fun analyze(
        message: String,
        state: ConversationState,
        entities: List<TrackedEntity>
    ): ClassifiedIntent {
        val trimmed = message.trim()
        val lower = trimmed.lowercase().trimEnd('.', '!', '?', ' ')

        // 1. Resolve references & pronouns against conversation state
        val resolution = referenceResolver.resolve(trimmed, state, entities)
        val rewrittenQuery = if (resolution?.resolvedEntity != null) {
            referenceResolver.rewriteQueryWithResolvedReference(trimmed, resolution)
        } else {
            trimmed
        }

        // 2. Control Stone Check (Android execution, apps, YouTube, device)
        val isControl = isDeviceControlRequest(lower)
        if (isControl) {
            return ClassifiedIntent(
                intent = ConversationIntent.CONTROL_REQUEST,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.98f),
                topic = state.activeTopic ?: "Device Control",
                subtopic = null,
                resolvedReference = resolution,
                responseMode = ResponseMode.ACTION_RESULT,
                detailLevel = DetailLevel.LEVEL_1,
                requiresSearch = false,
                requiresResearch = false,
                requiresControl = true,
                rewrittenQuery = rewrittenQuery
            )
        }

        // 3. Compression / Simplification requests
        if (lower == "make it short" || lower == "make it shorter" || lower.contains("shorter version") || lower == "briefly") {
            return ClassifiedIntent(
                intent = ConversationIntent.REQUEST_SHORTER,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.99f),
                topic = state.activeTopic,
                subtopic = null,
                resolvedReference = resolution,
                responseMode = ResponseMode.SUMMARY,
                detailLevel = DetailLevel.LEVEL_0,
                requiresSearch = false,
                requiresResearch = false,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        if (lower == "explain this simply" || lower == "explain it simply" || lower.contains("simple terms") || lower.contains("like i'm 5")) {
            return ClassifiedIntent(
                intent = ConversationIntent.REQUEST_SIMPLIFICATION,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.99f),
                topic = state.activeTopic,
                subtopic = null,
                resolvedReference = resolution,
                responseMode = ResponseMode.SIMPLIFIED,
                detailLevel = DetailLevel.LEVEL_1,
                requiresSearch = false,
                requiresResearch = false,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        if (lower.startsWith("summarize") || lower.contains("give me a summary")) {
            return ClassifiedIntent(
                intent = ConversationIntent.REQUEST_SUMMARY,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.97f),
                topic = state.activeTopic,
                subtopic = null,
                resolvedReference = resolution,
                responseMode = ResponseMode.SUMMARY,
                detailLevel = DetailLevel.LEVEL_1,
                requiresSearch = false,
                requiresResearch = false,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        // 4. Comparison requests: "Compare him with the Google CEO", "Compare X and Y"
        if (lower.startsWith("compare ") || lower.contains("difference between")) {
            return ClassifiedIntent(
                intent = ConversationIntent.REQUEST_COMPARISON,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.96f),
                topic = state.activeTopic,
                subtopic = "comparison",
                resolvedReference = resolution,
                responseMode = ResponseMode.COMPARISON,
                detailLevel = DetailLevel.LEVEL_3,
                requiresSearch = false,
                requiresResearch = false,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        // 5. Deep Research requests
        if (isDeepResearchRequest(lower)) {
            return ClassifiedIntent(
                intent = ConversationIntent.RESEARCH_REQUEST,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.99f),
                topic = state.activeTopic ?: resolution?.resolvedEntity ?: trimmed,
                subtopic = "deep_research",
                resolvedReference = resolution,
                responseMode = ResponseMode.RESEARCH,
                detailLevel = DetailLevel.LEVEL_5,
                requiresSearch = true,
                requiresResearch = true,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        // 6. Expansion Detection ("Tell me more", "I need more information", "Go deeper")
        if (expansionDetector.isExpansion(lower)) {
            val isComplete = lower.contains("complete information") || lower.contains("full details")
            val targetDetail = if (isComplete) DetailLevel.LEVEL_4 else DetailLevel.LEVEL_3

            return ClassifiedIntent(
                intent = ConversationIntent.EXPAND_PREVIOUS_ANSWER,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.99f),
                topic = state.activeTopic ?: resolution?.resolvedEntity,
                subtopic = state.activeSubtopic,
                resolvedReference = resolution,
                responseMode = ResponseMode.EXPANSION,
                detailLevel = targetDetail,
                requiresSearch = false,
                requiresResearch = false,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        // 7. Clarification / Correction
        val clar = clarificationDetector.isClarificationOrCorrection(lower)
        if (clar != null) {
            return ClassifiedIntent(
                intent = clar,
                confidence = IntentConfidence(ConfidenceLevel.MEDIUM, 0.85f),
                topic = state.activeTopic,
                subtopic = null,
                resolvedReference = resolution,
                responseMode = if (clar == ConversationIntent.REQUEST_CORRECTION) ResponseMode.CORRECTION else ResponseMode.CLARIFICATION,
                detailLevel = DetailLevel.LEVEL_2,
                requiresSearch = false,
                requiresResearch = false,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        // 8. Topic Change & Related Topic Change
        val (isTopicChange, isRelated) = topicChangeDetector.isTopicChange(lower, state)
        if (isTopicChange) {
            val intent = if (isRelated) ConversationIntent.RELATED_TOPIC_CHANGE else ConversationIntent.TOPIC_CHANGE
            return ClassifiedIntent(
                intent = intent,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.95f),
                topic = extractTopicFromChange(trimmed),
                subtopic = null,
                resolvedReference = resolution,
                responseMode = ResponseMode.DIRECT,
                detailLevel = DetailLevel.LEVEL_2,
                requiresSearch = requiresLiveSearch(lower),
                requiresResearch = false,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        // 9. Follow-Up Question ("Where was he born?", "What about his education?", "What is his salary?")
        if (followUpDetector.isFollowUp(trimmed, state) || (resolution != null && resolution.confidence >= 0.85f && state.turnNumber > 0)) {
            val needsSearch = requiresLiveSearch(lower) || lower.contains("salary") || lower.contains("current") || lower.contains("net worth")
            val subtopic = extractSubtopic(lower)

            return ClassifiedIntent(
                intent = ConversationIntent.FOLLOW_UP_QUESTION,
                confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.97f),
                topic = resolution?.resolvedEntity ?: state.activeTopic,
                subtopic = subtopic,
                resolvedReference = resolution,
                responseMode = ResponseMode.EXPLANATION,
                detailLevel = DetailLevel.LEVEL_2,
                requiresSearch = needsSearch,
                requiresResearch = false,
                requiresControl = false,
                rewrittenQuery = rewrittenQuery
            )
        }

        // 10. Default: New Question
        val needsSearch = requiresLiveSearch(lower)
        return ClassifiedIntent(
            intent = ConversationIntent.NEW_QUESTION,
            confidence = IntentConfidence(ConfidenceLevel.HIGH, 0.98f),
            topic = trimmed,
            subtopic = null,
            resolvedReference = resolution,
            responseMode = ResponseMode.DIRECT,
            detailLevel = DetailLevel.LEVEL_1,
            requiresSearch = needsSearch,
            requiresResearch = false,
            requiresControl = false,
            rewrittenQuery = rewrittenQuery
        )
    }

    private fun isDeviceControlRequest(lower: String): Boolean {
        return (lower.contains("youtube") && (lower.contains("play") || lower.contains("search") || lower.contains("open"))) ||
               lower.startsWith("open ") ||
               lower.startsWith("launch ") ||
               lower.contains("turn on ") ||
               lower.contains("turn off ") ||
               lower.contains("set alarm") ||
               lower.contains("take a photo")
    }

    private fun isDeepResearchRequest(lower: String): Boolean {
        return lower.startsWith("deep research") ||
               lower.contains("deep research") ||
               lower.contains("research deeply") ||
               lower.contains("compare multiple sources") ||
               lower.contains("investigate thoroughly") ||
               lower.contains("analyze deeply") ||
               lower.contains("find everything important about")
    }

    private fun requiresLiveSearch(lower: String): Boolean {
        return lower.contains("current") ||
               lower.contains("currently") ||
               lower.contains("today") ||
               lower.contains("latest") ||
               lower.contains("news") ||
               lower.contains("price") ||
               lower.contains("stock") ||
               lower.contains("revenue") ||
               lower.contains("salary") ||
               lower.contains("weather")
    }

    private fun extractSubtopic(lower: String): String? {
        return when {
            lower.contains("education") || lower.contains("study") || lower.contains("college") || lower.contains("degree") -> "Education"
            lower.contains("career") || lower.contains("job") || lower.contains("work") || lower.contains("history") -> "Career"
            lower.contains("salary") || lower.contains("compensation") || lower.contains("net worth") || lower.contains("earn") -> "Salary & Compensation"
            lower.contains("born") || lower.contains("birthplace") || lower.contains("early life") || lower.contains("origin") -> "Early Life & Birthplace"
            lower.contains("family") || lower.contains("wife") || lower.contains("children") -> "Personal Life"
            else -> null
        }
    }

    private fun extractTopicFromChange(trimmed: String): String {
        return trimmed
            .replace(Regex("(?i)^(?:now\\s+tell\\s+me\\s+about|what\\s+about|how\\s+about|tell\\s+me\\s+about)\\s+"), "")
            .trimEnd('?', '.')
            .trim()
    }
}
