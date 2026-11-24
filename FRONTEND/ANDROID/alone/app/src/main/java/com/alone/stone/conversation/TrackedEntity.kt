package com.alone.stone.conversation

/**
 * Supported Entity Categories tracked across conversation turns.
 */
enum class EntityType {
    PERSON,
    COMPANY,
    ORGANIZATION,
    PRODUCT,
    PLACE,
    MOVIE,
    APPLICATION,
    WEBSITE,
    TECHNOLOGY,
    EVENT,
    DOCUMENT,
    DEVICE,
    FILE,
    CONCEPT
}

/**
 * Structured entity tracked in conversational memory.
 */
data class TrackedEntity(
    val entityId: String,
    val name: String,
    val type: EntityType,
    val aliases: List<String> = emptyList(),
    val firstMentionTurn: Int = 1,
    var lastMentionTurn: Int = 1,
    var importance: Float = 1.0f,
    val confidence: Float = 1.0f,
    val attributes: MutableMap<String, String> = mutableMapOf()
) {
    fun matches(query: String): Boolean {
        val q = query.trim().lowercase()
        if (name.lowercase() == q || name.lowercase().contains(q)) return true
        return aliases.any { it.lowercase() == q || it.lowercase().contains(q) }
    }
}
