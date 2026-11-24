package com.alone.naturallanguage.models

enum class EntityType {
    APPLICATION,
    PERSON,
    QUERY,
    MEDIA_TITLE,
    WEBSITE_URL,
    DEVICE_FEATURE,
    UI_TARGET,
    INDEX_ORDINAL,
    DATE_TIME,
    RAW_PARAMETER
}

/**
 * Extracted semantic entity from natural language input.
 */
data class Entity(
    val type: EntityType,
    val value: String,
    val rawText: String = value,
    val indexValue: Int? = null,
    val confidence: Float = 1.0f
)
