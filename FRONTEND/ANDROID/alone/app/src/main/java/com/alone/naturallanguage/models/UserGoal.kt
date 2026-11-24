package com.alone.naturallanguage.models

import java.util.UUID

/**
 * Inferred user goal with metadata, target parameters, and task modification history.
 */
data class UserGoal(
    val id: String = UUID.randomUUID().toString(),
    val description: String,
    val targetApp: String? = null,
    val targetQuery: String? = null,
    val parameters: Map<String, Any?> = emptyMap(),
    val isModified: Boolean = false,
    val originalGoal: String? = null,
    val requiresScreenContext: Boolean = false
)
