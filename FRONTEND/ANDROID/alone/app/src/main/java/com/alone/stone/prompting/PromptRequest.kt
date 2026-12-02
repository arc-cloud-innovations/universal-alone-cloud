package com.alone.stone.prompting

data class PromptRequest(
    val userId: String = "android_user",
    val conversationId: String = "default_conv",
    val input: String,
    val context: PromptContext = PromptContext(),
    val preferences: PromptPreferences = PromptPreferences()
)
