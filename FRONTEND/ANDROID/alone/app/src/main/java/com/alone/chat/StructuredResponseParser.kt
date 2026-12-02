package com.alone.chat

import org.json.JSONObject

sealed class ParsedModelResponse {
    data class Answer(val text: String) : ParsedModelResponse()
    data class ToolCall(val tool: String, val arguments: Map<String, Any?>) : ParsedModelResponse()
    data class Clarification(val question: String) : ParsedModelResponse()
    data class AgentTask(val goal: String, val parameters: Map<String, Any?> = emptyMap()) : ParsedModelResponse()
}

object StructuredResponseParser {

    private val CODE_BLOCK_JSON = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```")

    fun parse(rawText: String): ParsedModelResponse {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return ParsedModelResponse.Answer("")

        // Check if entire text or code block contains a JSON object
        val jsonCandidate = if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            trimmed
        } else {
            CODE_BLOCK_JSON.find(trimmed)?.groupValues?.getOrNull(1)
        }

        if (jsonCandidate != null) {
            try {
                val obj = JSONObject(jsonCandidate)
                val type = obj.optString("type", "").lowercase()
                when (type) {
                    "tool_call" -> {
                        val tool = obj.optString("tool")
                        val argsObj = obj.optJSONObject("arguments")
                        val args = mutableMapOf<String, Any?>()
                        argsObj?.keys()?.forEach { k ->
                            args[k] = argsObj.get(k)
                        }
                        if (tool.isNotEmpty()) {
                            return ParsedModelResponse.ToolCall(tool, args)
                        }
                    }
                    "clarification" -> {
                        val q = obj.optString("question")
                        if (q.isNotEmpty()) return ParsedModelResponse.Clarification(q)
                    }
                    "agent_task" -> {
                        val goal = obj.optString("goal")
                        if (goal.isNotEmpty()) return ParsedModelResponse.AgentTask(goal)
                    }
                    "answer" -> {
                        val content = obj.optString("content")
                        if (content.isNotEmpty()) return ParsedModelResponse.Answer(content)
                    }
                }
            } catch (_: Exception) {
                // Not valid JSON -> fall through to regular answer
            }
        }

        return ParsedModelResponse.Answer(trimmed)
    }
}
