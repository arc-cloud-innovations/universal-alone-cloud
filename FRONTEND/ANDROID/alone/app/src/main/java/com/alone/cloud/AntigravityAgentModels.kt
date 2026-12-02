package com.alone.cloud

import java.util.UUID

enum class AgentStepType {
    THOUGHT,
    TOOL_CALL,
    COMMAND_RUN,
    COMMAND_OUTPUT,
    DIFF_UPDATE,
    VERIFICATION,
    STATUS
}

data class AntigravityAgentStep(
    val id: String = UUID.randomUUID().toString(),
    val type: AgentStepType = AgentStepType.STATUS,
    val title: String,
    val detail: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
    val isExpanded: Boolean = false
)

data class AntigravityArtifact(
    val title: String,
    val summary: String,
    val filePath: String,
    val linesAdded: Int = 0,
    val linesRemoved: Int = 0,
    val status: String = "READY"
)

enum class AntigravityTurnStatus {
    PENDING,
    STREAMING,
    COMPLETED,
    FAILED
}

data class AntigravityAgentTurn(
    val id: String = UUID.randomUUID().toString(),
    val taskId: String? = null,
    val role: String, // "user" or "assistant"
    val inputPrompt: String = "",
    val steps: List<AntigravityAgentStep> = emptyList(),
    val outputSummary: String = "",
    val artifact: AntigravityArtifact? = null,
    val status: AntigravityTurnStatus = AntigravityTurnStatus.COMPLETED,
    val modelBadge: String = "Google Antigravity agy v1.5.14",
    val latencyMs: Long = 0,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AntigravityApprovalRequest(
    val approvalId: String,
    val taskId: String,
    val actionType: String,
    val description: String,
    val diffPreview: String? = null
)

data class AntigravityTaskProgress(
    val taskId: String,
    val status: String,
    val steps: List<AntigravityAgentStep>,
    val finalSummary: String?,
    val artifact: AntigravityArtifact?,
    val isFinished: Boolean,
    val pendingApproval: AntigravityApprovalRequest? = null
)
