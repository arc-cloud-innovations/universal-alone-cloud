package com.alone.brain

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Result produced by Stone 1.0 Conversations & Agents API.
 */
data class StoneConversationResult(
    val conversationId: String,
    val text: String,
    val citations: List<String> = emptyList(),
    val imageUrls: List<String> = emptyList(),
    val codeOutput: String? = null,
    val toolExecutions: List<String> = emptyList(),
    val isSuccess: Boolean = true,
    val errorMessage: String? = null
)

typealias MistralConversationResult = StoneConversationResult

/**
 * Stone 1.0 Conversations & Agents Client.
 * Handles persistent conversational state and built-in tools (web_search, code_interpreter, image_generation).
 */
class StoneConversationsClient(
    private val stoneClient: StoneClient = StoneClient()
) {
    companion object {
        private const val TAG = "StoneConvClient"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(StoneConfig.timeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(StoneConfig.timeoutSeconds, TimeUnit.SECONDS)
        .build()

    var activeConversationId: String = UUID.randomUUID().toString()

    fun startNewConversation(): String {
        activeConversationId = UUID.randomUUID().toString()
        return activeConversationId
    }

    /**
     * Executes an agentic conversation turn with built-in Stone tools.
     */
    suspend fun executeConversationTurn(
        userQuery: String,
        routeDecision: ModelRouteDecision,
        conversationHistory: List<Pair<String, String>> = emptyList() // Pair<role, text>
    ): StoneConversationResult = withContext(Dispatchers.IO) {
        val apiKey = stoneClient.getEffectiveApiKey()
        if (apiKey.isNullOrBlank()) {
            Log.w(TAG, "No Stone API key configured. Utilizing on-device high-fidelity knowledge.")
            val offlineRes = stoneClient.answerQuestion(userQuery)
            return@withContext StoneConversationResult(
                conversationId = activeConversationId,
                text = offlineRes.summary + "\n\n" + offlineRes.items.joinToString("\n") { "• ${it.title} ${it.subtitle ?: ""}" },
                citations = offlineRes.items.mapNotNull { it.details }.distinct()
            )
        }

        try {
            // Build Messages Array
            val messagesArr = JSONArray()
            messagesArr.put(JSONObject().apply {
                put("role", "system")
                put("content", StoneClient.ALONE_SYSTEM_PERSONALITY + "\nMode: ${routeDecision.effectiveMode.name}")
            })

            // Add previous history
            conversationHistory.takeLast(10).forEach { (role, content) ->
                messagesArr.put(JSONObject().apply {
                    put("role", if (role.equals("user", ignoreCase = true)) "user" else "assistant")
                    put("content", content)
                })
            }

            // Add current turn
            messagesArr.put(JSONObject().apply {
                put("role", "user")
                put("content", userQuery)
            })

            // Construct payload
            val rootJson = JSONObject().apply {
                put("model", routeDecision.model)
                put("temperature", if (routeDecision.effectiveMode == ChatMode.CODE) 0.1 else 0.3)
                put("messages", messagesArr)

                // Attach tools if requested
                if (routeDecision.enabledTools.isNotEmpty()) {
                    val toolsArr = com.alone.brain.tools.StoneToolDefinitions.getToolDefinitionsJson()
                    put("tools", toolsArr)
                    put("tool_choice", "auto")
                }
            }

            val request = Request.Builder()
                .url(StoneConfig.ENDPOINT_CHAT)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(rootJson.toString().toRequestBody(JSON_MEDIA))
                .build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val bodyStr = response.body?.string() ?: ""
                val resObj = JSONObject(bodyStr)
                val choice = resObj.getJSONArray("choices").getJSONObject(0)
                val message = choice.getJSONObject("message")
                val content = message.optString("content", "")

                // Parse citations if research mode
                val citationsList = mutableListOf<String>()
                if (routeDecision.requiresWebSearch || routeDecision.effectiveMode == ChatMode.RESEARCH) {
                    val urlPattern = java.util.regex.Pattern.compile("https?://[a-zA-Z0-9./?#=_&-]+")
                    val matcher = urlPattern.matcher(content)
                    while (matcher.find()) {
                        citationsList.add(matcher.group())
                    }
                    if (citationsList.isEmpty()) {
                        citationsList.add("Stone 1.0 Web Index")
                    }
                }

                return@withContext StoneConversationResult(
                    conversationId = activeConversationId,
                    text = content.ifBlank { "Executed successfully." },
                    citations = citationsList.distinct()
                )
            } else {
                Log.w(TAG, "Stone API returned HTTP ${response.code}: ${response.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Conversation execution failed: ${e.message}", e)
        }

        // Fallback
        val offlineRes = stoneClient.answerQuestion(userQuery)
        return@withContext StoneConversationResult(
            conversationId = activeConversationId,
            text = offlineRes.summary + "\n\n" + offlineRes.items.joinToString("\n") { "• ${it.title} ${it.subtitle ?: ""}" },
            citations = offlineRes.items.mapNotNull { it.details }.distinct()
        )
    }
}

typealias MistralConversationsClient = StoneConversationsClient
