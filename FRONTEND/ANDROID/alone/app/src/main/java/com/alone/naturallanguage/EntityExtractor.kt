package com.alone.naturallanguage

import com.alone.naturallanguage.models.Entity
import com.alone.naturallanguage.models.EntityType
import java.util.Locale

/**
 * Extracts named entities, application identifiers, search queries, ordinals,
 * and parameters from natural language user input.
 */
class EntityExtractor {

    fun extractEntities(text: String): List<Entity> {
        val entities = mutableListOf<Entity>()
        val trimmed = text.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        // 1. Ordinals ("first", "second", "third", "2nd", etc.)
        val ordinalMap = mapOf(
            "first" to 1, "1st" to 1,
            "second" to 2, "2nd" to 2,
            "third" to 3, "3rd" to 3,
            "fourth" to 4, "4th" to 4,
            "fifth" to 5, "5th" to 5
        )
        for ((word, index) in ordinalMap) {
            if (lower.contains(word)) {
                entities.add(Entity(EntityType.INDEX_ORDINAL, index.toString(), word, index))
                break
            }
        }

        // 2. Multi-step target extraction ("open X and search for Y")
        val multiStepMatch = Regex(
            "(?:open|launch|go to)\\s+([a-zA-Z0-9]+)\\s+(?:and|then)\\s+(?:search(?: for)?|find|play)\\s+(.+)",
            RegexOption.IGNORE_CASE
        ).find(trimmed)

        if (multiStepMatch != null) {
            val app = multiStepMatch.groupValues[1].trim()
            val query = multiStepMatch.groupValues[2].trim()
            entities.add(Entity(EntityType.APPLICATION, app))
            entities.add(Entity(EntityType.QUERY, query))
            return entities
        }

        // 3. Search query extraction ("search for X", "find X")
        val searchMatch = Regex("(?:search(?: for)?|find|look up)\\s+(.+)", RegexOption.IGNORE_CASE).find(trimmed)
        if (searchMatch != null) {
            entities.add(Entity(EntityType.QUERY, searchMatch.groupValues[1].trim()))
        }

        // 4. Device Features (battery, wifi, bluetooth, flashlight)
        if (lower.contains("battery")) entities.add(Entity(EntityType.DEVICE_FEATURE, "battery"))
        if (lower.contains("wifi") || lower.contains("wi-fi")) entities.add(Entity(EntityType.DEVICE_FEATURE, "wifi"))
        if (lower.contains("bluetooth")) entities.add(Entity(EntityType.DEVICE_FEATURE, "bluetooth"))
        if (lower.contains("flashlight") || lower.contains("torch")) entities.add(Entity(EntityType.DEVICE_FEATURE, "flashlight"))

        return entities
    }
}
