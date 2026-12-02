package com.alone.tools.model

import com.alone.naturallanguage.models.ActionResult

enum class ToolRiskLevel {
    LOW,
    MEDIUM,
    HIGH
}

/**
 * Definition of a controlled Android tool.
 */
data class ToolDefinition(
    val name: String,
    val description: String,
    val parametersSchema: Map<String, String> = emptyMap(),
    val requiredPermissions: List<String> = emptyList(),
    val riskLevel: ToolRiskLevel = ToolRiskLevel.LOW,
    val execute: suspend (parameters: Map<String, Any>) -> ActionResult
)
