package com.alone.brain.memory

/**
 * Computes relevance scores for memory candidates against current turn context (Section 20).
 * Prevents prompt bloat and irrelevant memory injection (Section 19).
 */
class MemoryRanker {

    data class ScoredMemory(
        val memory: MemoryItem,
        val score: Float
    )

    fun rank(
        memories: List<MemoryItem>,
        currentMessage: String,
        activeTopic: String?,
        activeEntities: List<String>,
        activeProject: String?,
        userGoal: String?
    ): List<ScoredMemory> {
        val queryLower = currentMessage.lowercase()
        val queryTokens = extractTokens(queryLower)
        val now = System.currentTimeMillis()

        return memories
            .filter { !it.isDeleted }
            .map { mem ->
                val memLower = mem.content.lowercase()
                val memTokens = extractTokens(memLower)

                // 1. Semantic / Keyword similarity (0.30)
                val overlap = queryTokens.intersect(memTokens).size
                val keywordScore = if (queryTokens.isNotEmpty()) {
                    (overlap.toFloat() / queryTokens.size.toFloat()).coerceIn(0f, 1f)
                } else 0f

                // 2. Topic match (0.20)
                val topicScore = if (!activeTopic.isNullOrBlank() && memLower.contains(activeTopic.lowercase())) {
                    1.0f
                } else 0f

                // 3. Entity match (0.15)
                val entityMatches = activeEntities.count { memLower.contains(it.lowercase()) }
                val entityScore = if (activeEntities.isNotEmpty()) {
                    (entityMatches.toFloat() / activeEntities.size.toFloat()).coerceIn(0f, 1f)
                } else 0f

                // 4. Project match (0.10)
                val projectScore = if (!activeProject.isNullOrBlank() &&
                    (mem.projectId == activeProject || memLower.contains(activeProject.lowercase()))
                ) {
                    1.0f
                } else 0f

                // 5. Goal match (0.10)
                val goalScore = if (!userGoal.isNullOrBlank() && memLower.contains(userGoal.lowercase())) {
                    1.0f
                } else 0f

                // 6. Recency (0.05) - decay over 30 days
                val ageDays = (now - mem.updatedAt) / (1000f * 60 * 60 * 24)
                val recencyScore = (1.0f - (ageDays / 30f)).coerceIn(0f, 1f)

                // 7. Importance & Explicit creation bonus (0.10)
                val importanceScore = mem.importance.coerceIn(0f, 1f)
                val explicitBonus = if (mem.isUserCreated) 0.15f else 0f

                val finalScore = (keywordScore * 0.30f) +
                        (topicScore * 0.20f) +
                        (entityScore * 0.15f) +
                        (projectScore * 0.10f) +
                        (goalScore * 0.10f) +
                        (recencyScore * 0.05f) +
                        (importanceScore * 0.10f) +
                        explicitBonus

                ScoredMemory(mem, finalScore)
            }
            .sortedByDescending { it.score }
    }

    private fun extractTokens(text: String): Set<String> {
        val stopWords = setOf("the", "is", "a", "an", "and", "or", "in", "on", "at", "to", "for", "with", "that", "this", "my", "your", "what", "how", "who", "tell", "me")
        return text.split(Regex("[^a-zA-Z0-9]+"))
            .map { it.lowercase() }
            .filter { it.length > 2 && it !in stopWords }
            .toSet()
    }
}
