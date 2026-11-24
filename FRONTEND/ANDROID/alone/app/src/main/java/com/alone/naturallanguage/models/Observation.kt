package com.alone.naturallanguage.models

/**
 * Observed screen and device state captured during agent execution loops.
 */
data class Observation(
    val timestamp: Long = System.currentTimeMillis(),
    val foregroundApp: String? = null,
    val foregroundPackage: String? = null,
    val screenTitle: String? = null,
    val visibleElements: List<String> = emptyList(),
    val summary: String? = null,
    val rawData: Map<String, Any?> = emptyMap()
)
