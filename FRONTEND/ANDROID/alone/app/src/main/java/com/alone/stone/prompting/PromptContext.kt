package com.alone.stone.prompting

data class PromptContext(
    val lastTopic: String? = null,
    val currentEntity: String? = null,
    val previousAnswer: String? = null,
    val openApps: List<String> = emptyList(),
    val screenContext: Map<String, Any?> = emptyMap(),
    val projectContext: Map<String, Any?> = emptyMap()
)
