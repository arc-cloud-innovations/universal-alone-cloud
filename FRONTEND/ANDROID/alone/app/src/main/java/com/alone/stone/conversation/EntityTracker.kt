package com.alone.stone.conversation

import java.util.UUID

/**
 * Tracks, extracts, and resolves entities across conversation turns in Stone 1.0.
 */
class EntityTracker {
    private val trackedEntities = mutableListOf<TrackedEntity>()
    var activeEntity: TrackedEntity? = null
        private set

    fun getEntities(): List<TrackedEntity> = trackedEntities.toList()

    fun track(
        name: String,
        type: EntityType,
        aliases: List<String> = emptyList(),
        currentTurn: Int = 1,
        importance: Float = 1.0f
    ): TrackedEntity {
        val trimmed = name.trim()
        val existing = trackedEntities.firstOrNull {
            it.name.equals(trimmed, ignoreCase = true) || it.aliases.any { a -> a.equals(trimmed, ignoreCase = true) }
        }

        if (existing != null) {
            existing.lastMentionTurn = currentTurn
            existing.importance += 0.2f
            activeEntity = existing
            return existing
        }

        val newEntity = TrackedEntity(
            entityId = UUID.randomUUID().toString(),
            name = trimmed,
            type = type,
            aliases = aliases,
            firstMentionTurn = currentTurn,
            lastMentionTurn = currentTurn,
            importance = importance,
            confidence = 0.95f
        )
        trackedEntities.add(newEntity)
        activeEntity = newEntity
        return newEntity
    }

    fun setActive(entityName: String) {
        val found = find(entityName)
        if (found != null) {
            activeEntity = found
        }
    }

    fun find(query: String): TrackedEntity? {
        val q = query.trim().lowercase()
        return trackedEntities.firstOrNull { it.matches(q) }
    }

    fun findByType(type: EntityType): List<TrackedEntity> {
        return trackedEntities.filter { it.type == type }
    }

    fun clear() {
        trackedEntities.clear()
        activeEntity = null
    }

    /**
     * Extracts common entities from user queries or assistant responses using heuristics & patterns.
     */
    fun extractFromTurn(text: String, turnNumber: Int) {
        val trimmed = text.trim()

        // 1. CEO patterns: "Who is the Google CEO?", "Apple CEO", "Tim Cook"
        val ceoMatch = Regex("(?i)\\b([A-Z][a-z0-9]+(?:\\s+[A-Z][a-z0-9]+)*)\\s+(?:CEO|chief executive)\\b").find(trimmed)
        if (ceoMatch != null) {
            val company = ceoMatch.groupValues[1].trim()
            track(company, EntityType.COMPANY, currentTurn = turnNumber)
        }

        // Direct company mentions
        val knownCompanies = listOf("Google", "Alphabet", "Apple", "Microsoft", "Meta", "Amazon", "Tesla", "OpenAI", "Nvidia", "Samsung", "Sony", "Netflix", "YouTube")
        for (company in knownCompanies) {
            if (Regex("(?i)\\b$company\\b").containsMatchIn(trimmed)) {
                val entityType = if (company == "YouTube") EntityType.APPLICATION else EntityType.COMPANY
                track(company, entityType, currentTurn = turnNumber)
            }
        }

        // Known Key People
        val knownPeople = mapOf(
            "Sundar Pichai" to listOf("Sundar", "Google CEO", "Alphabet CEO"),
            "Satya Nadella" to listOf("Satya", "Microsoft CEO"),
            "Tim Cook" to listOf("Cook", "Apple CEO"),
            "Elon Musk" to listOf("Musk", "Tesla CEO", "xAI CEO"),
            "Mark Zuckerberg" to listOf("Zuckerberg", "Meta CEO"),
            "Sam Altman" to listOf("Altman", "OpenAI CEO"),
            "Jensen Huang" to listOf("Jensen", "Nvidia CEO")
        )
        for ((person, aliases) in knownPeople) {
            if (Regex("(?i)\\b$person\\b").containsMatchIn(trimmed) || aliases.any { Regex("(?i)\\b$it\\b").containsMatchIn(trimmed) }) {
                track(person, EntityType.PERSON, aliases = aliases, currentTurn = turnNumber, importance = 2.0f)
            }
        }

        // Tech concepts
        val knownConcepts = listOf("recursion", "TCP", "photosynthesis", "quantum computing", "neural network", "machine learning")
        for (concept in knownConcepts) {
            if (Regex("(?i)\\b$concept\\b").containsMatchIn(trimmed)) {
                track(concept, EntityType.CONCEPT, currentTurn = turnNumber)
            }
        }
    }
}
