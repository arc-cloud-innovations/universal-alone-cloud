package com.alone.stone.prompting

data class PromptResult(
    val promptId: String,
    val rawInput: String,
    val normalizedInput: String,
    val intent: String,
    val intentConfidence: Double,
    val topics: List<String> = emptyList(),
    val entities: List<String> = emptyList(),
    val knowledgeDepth: String = "NORMAL",
    val freshness: String = "STABLE",
    val knowledgeRequired: Boolean = false,
    val contextRequired: Boolean = false,
    val researchRequired: Boolean = false,
    val visionRequired: Boolean = false,
    val agentRequired: Boolean = false,
    val memoryRequired: Boolean = false,
    val reasoningStrategy: String = "DIRECT",
    val isAmbiguous: Boolean = false,
    val clarificationPrompt: String? = null
)
