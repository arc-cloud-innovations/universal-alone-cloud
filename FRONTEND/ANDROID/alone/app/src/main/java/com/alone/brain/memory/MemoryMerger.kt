package com.alone.brain.memory

/**
 * Detects duplicate memories and merges them to avoid redundant clutter (Section 42).
 * Example:
 * - "User is building ALONE."
 * - "User is developing ALONE."
 * -> Merged into: "User is developing the ALONE project."
 */
class MemoryMerger {

    fun findDuplicate(newMemory: MemoryItem, existingMemories: List<MemoryItem>): MemoryItem? {
        val newContent = newMemory.content.trim().lowercase()

        for (existing in existingMemories) {
            if (existing.isDeleted) continue
            val existingContent = existing.content.trim().lowercase()

            // Exact match
            if (newContent == existingContent) return existing

            // Same project / type entity overlap
            if (newMemory.type == existing.type) {
                // If both mention the same project name or subject
                val newWords = extractKeyTokens(newContent)
                val existingWords = extractKeyTokens(existingContent)
                val commonTokens = newWords.intersect(existingWords)

                if (commonTokens.isNotEmpty()) {
                    val minSize = minOf(newWords.size, existingWords.size)
                    val overlapRatio = if (minSize > 0) commonTokens.size.toDouble() / minSize else 0.0
                    if (overlapRatio >= 0.50) {
                        return existing
                    }
                }
            }
        }
        return null
    }

    fun merge(existing: MemoryItem, incoming: MemoryItem): MemoryItem {
        // Prefer explicit user instruction, higher importance, or latest update
        val preferIncoming = incoming.isUserCreated || incoming.importance >= existing.importance
        val chosenContent = if (preferIncoming) incoming.content else existing.content
        val mergedImportance = maxOf(existing.importance, incoming.importance)
        val mergedConfidence = maxOf(existing.confidence, incoming.confidence)

        val mergedData = existing.structuredData.toMutableMap()
        mergedData.putAll(incoming.structuredData)

        return existing.copy(
            content = chosenContent,
            importance = mergedImportance,
            confidence = mergedConfidence,
            structuredData = mergedData,
            updatedAt = System.currentTimeMillis(),
            lastAccessedAt = System.currentTimeMillis(),
            isUserCreated = existing.isUserCreated || incoming.isUserCreated
        )
    }

    private fun extractKeyTokens(text: String): Set<String> {
        val stopWords = setOf("the", "is", "a", "an", "and", "or", "in", "on", "at", "to", "for", "with", "that", "my", "user")
        return text.split(Regex("[^a-zA-Z0-9]+"))
            .map { it.lowercase() }
            .filter { it.length > 2 && it !in stopWords }
            .toSet()
    }
}
