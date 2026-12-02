package com.alone.stone.search

import com.alone.brain.web.AloneWebSearchEngine
import com.alone.stone.conversation.EvidenceItem
import com.alone.stone.conversation.SourceItem
import com.alone.stone.conversation.TrackedEntity

/**
 * Builds conversation-aware search queries (Section 22).
 * Translates contextual references into entity-grounded queries:
 * - "Where was he born?" -> "Sundar Pichai birthplace"
 * - "What is his salary?" -> "Sundar Pichai salary compensation"
 * - "Tell me about his career" -> "Sundar Pichai career biography"
 */
class SearchQueryBuilder {

    fun buildQuery(rawQuery: String, activeEntity: TrackedEntity?, activeTopic: String?): String {
        val trimmed = rawQuery.trim()
        val entityName = activeEntity?.name ?: activeTopic ?: return trimmed
        val lower = trimmed.lowercase()

        // 1. Where was he/she born
        if (lower.contains("born") || lower.contains("birthplace")) {
            return "$entityName birthplace early life"
        }

        // 2. Salary / Net worth / Earnings
        if (lower.contains("salary") || lower.contains("compensation") || lower.contains("earn") || lower.contains("net worth")) {
            return "$entityName salary compensation net worth"
        }

        // 3. Education
        if (lower.contains("education") || lower.contains("college") || lower.contains("degree")) {
            return "$entityName education degrees"
        }

        // 4. Career
        if (lower.contains("career") || lower.contains("job") || lower.contains("roles")) {
            return "$entityName career background history"
        }

        // 5. Replace pronouns directly
        return trimmed
            .replace(Regex("(?i)\\bhis\\b"), "$entityName's")
            .replace(Regex("(?i)\\bher\\b"), "$entityName's")
            .replace(Regex("(?i)\\bhe\\b"), entityName)
            .replace(Regex("(?i)\\bshe\\b"), entityName)
            .replace(Regex("(?i)\\bit\\b"), entityName)
    }
}

/**
 * Production Search Engine for Stone 1.0 (Section 18).
 */
class SearchEngine(
    private val queryBuilder: SearchQueryBuilder = SearchQueryBuilder(),
    private val webEngine: AloneWebSearchEngine = AloneWebSearchEngine()
) {

    suspend fun search(
        userQuery: String,
        activeEntity: TrackedEntity?,
        activeTopic: String?
    ): Pair<String, List<SourceItem>> {
        val optimizedQuery = queryBuilder.buildQuery(userQuery, activeEntity, activeTopic)
        val rawResults = webEngine.searchWeb(optimizedQuery, maxResults = 5)

        val sources = rawResults.map {
            SourceItem(
                title = it.title,
                url = it.url,
                sourceType = "web",
                content = it.snippet,
                relevance = 0.95f
            )
        }

        return optimizedQuery to sources
    }
}
