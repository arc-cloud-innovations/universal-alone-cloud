package com.alone.brain

import kotlinx.coroutines.flow.Flow

/**
 * Health status descriptor for AI Brain Gateway.
 */
data class BrainHealth(
    val healthy: Boolean,
    val activeProvider: String,
    val message: String = "",
    val latencyMs: Long = 0L
)

/**
 * Unified gateway abstraction connecting Android to the AI Brain.
 * Decouples Android components from any specific model provider (Ollama, Mistral, Local).
 * Section 40: Multi-modal operation gateway for Mistral AI platform.
 */
interface BrainGateway : Brain {
    /**
     * Check the operational readiness of the brain provider.
     */
    suspend fun healthCheck(): BrainHealth

    suspend fun chat(
        prompt: String,
        model: String = "auto",
        context: AssistantContext = AssistantContext(prompt)
    ): AgentResponse = executeConversation(UserRequest(prompt), context)

    fun stream(
        prompt: String,
        model: String = "auto",
        context: AssistantContext = AssistantContext(prompt)
    ): Flow<String>

    suspend fun plan(
        goal: String,
        context: AssistantContext = AssistantContext(goal)
    ): AgentPlan = understand(UserRequest(goal), context)

    suspend fun analyzeImage(
        imageData: ByteArray,
        prompt: String = "Analyze this screen"
    ): String = "Image analysis not supported in local gateway."

    suspend fun transcribe(
        audioBytes: ByteArray,
        language: String = "en"
    ): String = ""

    suspend fun synthesizeSpeech(
        text: String,
        voice: String = "default"
    ): ByteArray = ByteArray(0)

    suspend fun embed(
        text: String,
        isCode: Boolean = false
    ): List<Float> = emptyList()

    suspend fun moderate(
        text: String
    ): Boolean = true
}
