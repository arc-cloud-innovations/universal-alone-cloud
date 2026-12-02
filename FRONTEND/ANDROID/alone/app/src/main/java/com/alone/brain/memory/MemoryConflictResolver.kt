package com.alone.brain.memory

/**
 * Detects conflicts between new incoming information and existing memories (Section 43).
 * Example:
 * Memory: "Project name = ALONE"
 * New: "Project name = something else"
 * Do not silently keep both as current truth; supersede old memory with updated truth.
 */
class MemoryConflictResolver {

    /**
     * Checks if [incoming] contradicts an [existing] memory of the same type.
     */
    fun detectConflict(incoming: MemoryItem, existing: MemoryItem): Boolean {
        if (incoming.id == existing.id || existing.isDeleted) return false

        // Project name conflict
        if (incoming.type == MemoryType.PROJECT && existing.type == MemoryType.PROJECT) {
            val incomingProject = incoming.structuredData["project_name"] as? String
            val existingProject = existing.structuredData["project_name"] as? String
            if (incomingProject != null && existingProject != null && !incomingProject.equals(existingProject, ignoreCase = true)) {
                // If both are marked as the user's primary/active project
                return true
            }
        }

        // Explicit preference conflict (e.g. "User prefers dark mode" vs "User prefers light mode")
        if (incoming.type == MemoryType.PREFERENCE && existing.type == MemoryType.PREFERENCE) {
            val incomingKey = incoming.structuredData["preference_key"] as? String
            val existingKey = existing.structuredData["preference_key"] as? String
            if (incomingKey != null && incomingKey == existingKey) {
                return true
            }
        }

        return false
    }

    /**
     * Resolves conflict by superseding the older memory with the newer information.
     */
    fun resolveConflict(older: MemoryItem, newer: MemoryItem): MemoryItem {
        return older.copy(
            content = newer.content,
            structuredData = newer.structuredData + mapOf(
                "previous_value" to older.content,
                "superseded_at" to System.currentTimeMillis()
            ),
            importance = newer.importance,
            confidence = newer.confidence,
            updatedAt = System.currentTimeMillis(),
            lastAccessedAt = System.currentTimeMillis()
        )
    }
}
