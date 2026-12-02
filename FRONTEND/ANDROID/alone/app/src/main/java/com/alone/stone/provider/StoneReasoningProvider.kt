package com.alone.stone.provider

data class ReasoningRequest(
    val prompt: String,
    val systemPrompt: String? = null,
    val temperature: Float = 0.7f,
    val maxTokens: Int = 1024
)

data class ReasoningResponse(
    val text: String,
    val finishReason: String = "stop",
    val provider: String = "stone"
)

/**
 * Pluggable reasoning provider abstraction (Section 33, 59).
 * Decouples Stone intelligence architecture from specific models (Mistral, Gemini, Claude, OpenAI).
 */
interface StoneReasoningProvider {
    suspend fun generate(request: ReasoningRequest): ReasoningResponse
}
