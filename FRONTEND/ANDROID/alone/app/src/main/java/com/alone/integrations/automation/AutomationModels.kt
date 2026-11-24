package com.alone.integrations.automation

data class AutomationPlanStep(
    val stepNumber: Int,
    val title: String,
    val description: String,
    val actionType: String,
    val requiresApproval: Boolean,
    val status: String
)

data class AutomationTaskEventItem(
    val eventId: String,
    val taskId: String,
    val eventType: String,
    val message: String,
    val timestampMs: Long
)

data class AutomationApprovalItem(
    val approvalId: String,
    val taskId: String,
    val actionType: String,
    val description: String,
    val status: String
)

data class AutomationVerificationData(
    val buildPassed: Boolean,
    val testsPassed: Int,
    val testsFailed: Int,
    val diffLinesAdded: Int,
    val diffLinesRemoved: Int,
    val testSummary: String
)

data class AutomationTaskModel(
    val taskId: String,
    val goal: String,
    val projectId: String,
    val branchName: String,
    val status: String,
    val planSteps: List<AutomationPlanStep> = emptyList(),
    val events: List<AutomationTaskEventItem> = emptyList(),
    val approvals: List<AutomationApprovalItem> = emptyList(),
    val verification: AutomationVerificationData? = null,
    val errorMessage: String? = null
)
