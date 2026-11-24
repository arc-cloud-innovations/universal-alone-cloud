package com.alone.stone.prompting

data class PromptPreferences(
    val language: String = "English",
    val verbosity: String = "normal",
    val format: String = "text",
    val includeCode: Boolean = false,
    val includeSources: Boolean = false,
    val technicalLevel: String = "general"
)
