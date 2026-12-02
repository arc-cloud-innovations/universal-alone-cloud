package com.alone.brain.memory

/**
 * Memory Privacy, Expiration, and User Settings (Section 47, 48, 85).
 */
class MemoryPolicy(
    var isMemoryEnabled: Boolean = true,
    var saveUsefulMemoriesAutomatically: Boolean = true,
    var saveExplicitMemoriesOnly: Boolean = false,
    var askBeforeSavingMemories: Boolean = false,
    var defaultRetentionDays: Int = 365,
    var workingMemoryTtlMinutes: Long = 60,
    var sessionMemoryTtlHours: Long = 24
) {

    /**
     * Checks if a memory item has expired.
     */
    fun isExpired(memory: MemoryItem, currentTime: Long = System.currentTimeMillis()): Boolean {
        if (memory.expiresAt != null && currentTime > memory.expiresAt) {
            return true
        }
        return false
    }

    /**
     * Determines whether an extracted memory candidate should be persisted according to policy.
     */
    fun shouldPersist(memory: MemoryItem): Boolean {
        if (!isMemoryEnabled) return false
        if (memory.isDeleted) return false

        // Always persist explicit user commands
        if (memory.isUserCreated) return true

        // If user configured to save explicit memories only, ignore automatic extractions
        if (saveExplicitMemoriesOnly) return false

        // Automatic memory: must pass minimum confidence and importance thresholds
        return saveUsefulMemoriesAutomatically &&
                memory.confidence >= 0.70f &&
                memory.importance >= 0.40f
    }

    /**
     * Sanitizes content to prevent storing sensitive personal information (passwords, payment info) (Section 48).
     */
    fun containsSensitiveData(content: String): Boolean {
        val lower = content.lowercase()
        return lower.contains("password") ||
                lower.contains("credit card") ||
                lower.contains("cvv") ||
                lower.contains("secret key") ||
                lower.contains("pin code") ||
                lower.contains("api_key")
    }
}
