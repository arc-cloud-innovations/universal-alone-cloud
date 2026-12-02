package com.alone.brain.memory

/**
 * Hybrid Memory Retrieval Engine (Section 19, 21, 22).
 * Selects only top-ranked relevant memories to prevent context pollution and token waste.
 */
class MemoryRetriever(
    private val ranker: MemoryRanker = MemoryRanker(),
    private val minRelevanceThreshold: Float = 0.20f,
    private val maxMemoriesToInject: Int = 4
) {

    /**
     * Retrieves the most relevant memories for the current message and context.
     */
    fun retrieveRelevant(
        availableMemories: List<MemoryItem>,
        currentMessage: String,
        activeTopic: String? = null,
        activeEntities: List<String> = emptyList(),
        activeProject: String? = null,
        userGoal: String? = null
    ): List<MemoryItem> {
        if (availableMemories.isEmpty()) return emptyList()

        // Filter out expired or deleted
        val valid = availableMemories.filter { !it.isDeleted }

        val ranked = ranker.rank(
            memories = valid,
            currentMessage = currentMessage,
            activeTopic = activeTopic,
            activeEntities = activeEntities,
            activeProject = activeProject,
            userGoal = userGoal
        )

        return ranked
            .filter { it.score >= minRelevanceThreshold }
            .take(maxMemoriesToInject)
            .map { it.memory }
    }

    /**
     * Direct query search across memory content (for "What do you know about X?", "What is my project called?").
     */
    fun searchDirect(query: String, memories: List<MemoryItem>): List<MemoryItem> {
        val qTokens = query.lowercase().split(Regex("[^a-zA-Z0-9]+")).filter { it.length > 2 }
        if (qTokens.isEmpty()) return emptyList()

        val stopWords = setOf("what", "where", "when", "which", "who", "whom", "whose", "why", "how", "tell", "does", "have", "with", "this", "that", "the", "are", "you", "about")
        val meaningfulTokens = qTokens.filter { it !in stopWords }
        val tokensToUse = if (meaningfulTokens.isNotEmpty()) meaningfulTokens else qTokens

        return memories
            .filter { !it.isDeleted }
            .filter { mem ->
                val lower = mem.content.lowercase()
                tokensToUse.any { token -> lower.contains(token) }
            }
            .sortedByDescending { it.importance }
    }
}
