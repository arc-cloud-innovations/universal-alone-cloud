package com.alone.brain

data class UserRequest(
    val query: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class AssistantContext(
    val rawQuery: String,
    val screenText: String = "",
    val hasScreenshot: Boolean = false,
    val packageName: String = "",
    val isSessionActive: Boolean = true
)

data class AgentPlan(
    val isAllowed: Boolean = true,
    val reason: String = "",
    val steps: List<String> = emptyList(),
    val targetIntent: String = "UNKNOWN",
    val targetParameter: String = "",
    val requiresScreenObservation: Boolean = false,
    val requiresConfirmation: Boolean = false
)

data class AgentResponse(
    val text: String,
    val requiresConfirmation: Boolean = false,
    val isError: Boolean = false,
    val toolResult: Any? = null
)

/**
 * High-level Brain abstraction for ALONE.
 * Enables natural understanding, reasoning, planning, and contextual responses.
 */
interface Brain {
    suspend fun understand(
        request: UserRequest,
        context: AssistantContext
    ): AgentPlan

    suspend fun executeConversation(
        request: UserRequest,
        context: AssistantContext
    ): AgentResponse
}
