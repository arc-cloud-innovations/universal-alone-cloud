package com.alone.stone.conversation

import com.alone.stone.intent.ConfidenceLevel

data class ResolvedReference(
    val reference: String,
    val resolvedEntity: String?,
    val entityType: EntityType?,
    val confidence: Float,
    val confidenceLevel: ConfidenceLevel,
    val needsClarification: Boolean = false,
    val clarificationPrompt: String? = null
)

/**
 * Resolves pronouns, demonstratives, and references to previous entities or topics.
 * Enforces strict ambiguity checking when multiple plausible entities are present.
 */
class ReferenceResolver {

    /**
     * Resolves references in [message] against current [state] and [entities].
     */
    fun resolve(
        message: String,
        state: ConversationState,
        entities: List<TrackedEntity>
    ): ResolvedReference? {
        val trimmed = message.trim()
        val lower = trimmed.lowercase()

        // 1. Check Personal Pronouns: he / his / him
        if (containsToken(lower, listOf("he", "his", "him", "himself"))) {
            val refToken = findFirstToken(lower, listOf("he", "his", "him", "himself")) ?: "he"
            val persons = entities.filter { it.type == EntityType.PERSON }

            if (persons.size > 1 && hasCompetingRecentPersons(persons, state.turnNumber)) {
                // Ambiguity check (Section 34)
                val names = persons.joinToString(" or ") { it.name }
                return ResolvedReference(
                    reference = refToken,
                    resolvedEntity = null,
                    entityType = EntityType.PERSON,
                    confidence = 0.45f,
                    confidenceLevel = ConfidenceLevel.LOW,
                    needsClarification = true,
                    clarificationPrompt = "Do you mean $names?"
                )
            }

            val targetPerson = persons.maxByOrNull { it.lastMentionTurn * 10f + it.importance }
                ?: (if (state.activeEntity?.type == EntityType.PERSON) state.activeEntity else null)

            if (targetPerson != null) {
                return ResolvedReference(
                    reference = refToken,
                    resolvedEntity = targetPerson.name,
                    entityType = EntityType.PERSON,
                    confidence = 0.98f,
                    confidenceLevel = ConfidenceLevel.HIGH
                )
            }
        }

        // 2. Check Female Pronouns: she / her / hers
        if (containsToken(lower, listOf("she", "her", "hers", "herself"))) {
            val refToken = findFirstToken(lower, listOf("she", "her", "hers", "herself")) ?: "she"
            val persons = entities.filter { it.type == EntityType.PERSON }
            val target = persons.maxByOrNull { it.lastMentionTurn * 10f + it.importance }
                ?: state.activeEntity
            if (target != null) {
                return ResolvedReference(
                    reference = refToken,
                    resolvedEntity = target.name,
                    entityType = EntityType.PERSON,
                    confidence = 0.95f,
                    confidenceLevel = ConfidenceLevel.HIGH
                )
            }
        }

        // 3. Check Neuter Pronouns / Demonstratives: it / this / that
        if (containsToken(lower, listOf("it", "its", "this", "that", "these", "those"))) {
            val refToken = findFirstToken(lower, listOf("it", "its", "this", "that", "these", "those")) ?: "it"

            // Check if referring to a company or product or concept
            val nonPersons = entities.filter { it.type != EntityType.PERSON }
            val target = nonPersons.maxByOrNull { it.lastMentionTurn * 10f + it.importance }
                ?: state.activeTopic?.let { TrackedEntity(it, it, EntityType.CONCEPT) }
                ?: state.activeEntity

            if (target != null) {
                return ResolvedReference(
                    reference = refToken,
                    resolvedEntity = target.name,
                    entityType = target.type,
                    confidence = 0.92f,
                    confidenceLevel = ConfidenceLevel.HIGH
                )
            }
        }

        // 4. Definite Noun Phrases: "the person", "the company", "the CEO", "same person", "same company", "the previous one", "the above"
        if (lower.contains("the person") || lower.contains("same person") || lower.contains("this person")) {
            val targetPerson = entities.filter { it.type == EntityType.PERSON }
                .maxByOrNull { it.lastMentionTurn * 10f + it.importance } ?: state.activeEntity
            if (targetPerson != null) {
                return ResolvedReference(
                    reference = "the person",
                    resolvedEntity = targetPerson.name,
                    entityType = EntityType.PERSON,
                    confidence = 0.99f,
                    confidenceLevel = ConfidenceLevel.HIGH
                )
            }
        }

        if (lower.contains("the company") || lower.contains("same company") || lower.contains("this company")) {
            val targetCompany = entities.filter { it.type == EntityType.COMPANY }
                .maxByOrNull { it.lastMentionTurn * 10f + it.importance }
            if (targetCompany != null) {
                return ResolvedReference(
                    reference = "the company",
                    resolvedEntity = targetCompany.name,
                    entityType = EntityType.COMPANY,
                    confidence = 0.98f,
                    confidenceLevel = ConfidenceLevel.HIGH
                )
            }
        }

        val hasExplicitCompanyBeforeCeo = Regex("(?i)\\b(?:microsoft|apple|google|amazon|meta|tesla|nvidia|openai|netflix|samsung)\\s+ceo\\b").containsMatchIn(lower)
        if (!hasExplicitCompanyBeforeCeo && (lower.contains("the ceo") || lower == "ceo" || lower.endsWith(" the ceo"))) {
            val target = entities.firstOrNull { it.name.contains("CEO", ignoreCase = true) || it.aliases.any { a -> a.contains("CEO", ignoreCase = true) } }
                ?: state.activeEntity
            if (target != null) {
                return ResolvedReference(
                    reference = "the CEO",
                    resolvedEntity = target.name,
                    entityType = EntityType.PERSON,
                    confidence = 0.95f,
                    confidenceLevel = ConfidenceLevel.HIGH
                )
            }
        }

        if (lower.contains("the previous one") || lower.contains("the earlier one") || lower.contains("above")) {
            val target = state.activeEntity ?: state.activeTopic?.let { TrackedEntity(it, it, EntityType.CONCEPT) }
            if (target != null) {
                return ResolvedReference(
                    reference = "previous one",
                    resolvedEntity = target.name,
                    entityType = target.type,
                    confidence = 0.90f,
                    confidenceLevel = ConfidenceLevel.HIGH
                )
            }
        }

        return null
    }

    /**
     * Replaces pronoun / reference occurrences in [query] with the resolved entity name.
     * E.g. "Where was he born?" -> "Where was Sundar Pichai born?"
     * E.g. "What is his salary?" -> "What is Sundar Pichai's salary?"
     */
    fun rewriteQueryWithResolvedReference(query: String, resolution: ResolvedReference): String {
        val resolved = resolution.resolvedEntity ?: return query
        val trimmed = query.trim()

        return trimmed
            .replace(Regex("(?i)\\bhis\\b"), "$resolved's")
            .replace(Regex("(?i)\\bher\\b"), "$resolved's")
            .replace(Regex("(?i)\\bhe\\b"), resolved)
            .replace(Regex("(?i)\\bshe\\b"), resolved)
            .replace(Regex("(?i)\\bhim\\b"), resolved)
            .replace(Regex("(?i)\\babout\\s+(?:it|this|that|him|her)\\b"), "about $resolved")
            .replace(Regex("(?i)\\bthe\\s+person\\b"), resolved)
            .replace(Regex("(?i)\\bsame\\s+person\\b"), resolved)
            .replace(Regex("(?i)\\bthe\\s+company\\b"), resolved)
    }

    private fun containsToken(text: String, tokens: List<String>): Boolean {
        return tokens.any { Regex("(?i)\\b$it\\b").containsMatchIn(text) }
    }

    private fun findFirstToken(text: String, tokens: List<String>): String? {
        return tokens.firstOrNull { Regex("(?i)\\b$it\\b").containsMatchIn(text) }
    }

    private fun hasCompetingRecentPersons(persons: List<TrackedEntity>, currentTurn: Int): Boolean {
        // If 2 or more persons were mentioned in the last 1 or 2 turns with equal importance
        val recent = persons.filter { currentTurn - it.lastMentionTurn <= 1 }
        return recent.size > 1
    }
}
