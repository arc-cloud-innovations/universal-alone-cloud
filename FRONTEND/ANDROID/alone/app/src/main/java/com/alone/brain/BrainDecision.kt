package com.alone.brain

import org.json.JSONArray
import org.json.JSONObject

/**
 * Structured decision and response model produced by Mistral AI Brain.
 * Corresponds to Section 27 (Structured Response Generation) of the specification.
 */
data class BrainDecision(
    val intent: String = "UNKNOWN",
    val task: String = "",
    val action_required: Boolean = false,
    val tool_calls: List<ToolCall> = emptyList(),
    val requires_confirmation: Boolean = false,
    val response: String = "",
    val task_status: String = "completed"
) {
    companion object {
        fun fromJson(jsonStr: String, fallbackText: String = ""): BrainDecision {
            return try {
                val json = JSONObject(jsonStr)
                val intent = json.optString("intent", "UNKNOWN")
                val task = json.optString("task", intent)
                val actionRequired = json.optBoolean("action_required", false)
                val requiresConfirmation = json.optBoolean("requires_confirmation", false)
                val response = json.optString("response", fallbackText)
                val status = json.optString("task_status", "completed")

                val calls = mutableListOf<ToolCall>()
                val arr = json.optJSONArray("tool_calls")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val name = item.optString("name", "")
                        val argsObj = item.optJSONObject("arguments")
                        val argsMap = mutableMapOf<String, Any>()
                        if (argsObj != null) {
                            val keys = argsObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                argsMap[k] = argsObj.get(k)
                            }
                        }
                        if (name.isNotBlank()) {
                            calls.add(ToolCall(name = name, arguments = argsMap))
                        }
                    }
                }

                BrainDecision(
                    intent = intent,
                    task = task,
                    action_required = actionRequired,
                    tool_calls = calls,
                    requires_confirmation = requiresConfirmation,
                    response = response,
                    task_status = status
                )
            } catch (e: Exception) {
                BrainDecision(
                    intent = "ANSWER_QUESTION",
                    task = "answer_question",
                    action_required = false,
                    response = fallbackText.ifBlank { "Understood." },
                    task_status = "completed"
                )
            }
        }
    }

    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("intent", intent)
            put("task", task)
            put("action_required", action_required)
            put("requires_confirmation", requires_confirmation)
            put("response", response)
            put("task_status", task_status)
            val arr = JSONArray()
            for (call in tool_calls) {
                arr.put(JSONObject().apply {
                    put("name", call.name)
                    put("arguments", JSONObject(call.arguments))
                })
            }
            put("tool_calls", arr)
        }
    }
}

data class ToolCall(
    val name: String,
    val arguments: Map<String, Any> = emptyMap()
)

data class ToolCallPayload(
    val id: String,
    val name: String,
    val arguments: JSONObject
)

data class StoneChatResponse(
    val content: String,
    val toolCalls: List<ToolCallPayload>,
    val rawMessage: JSONObject,
    val finishReason: String
)

typealias MistralChatResponse = StoneChatResponse


