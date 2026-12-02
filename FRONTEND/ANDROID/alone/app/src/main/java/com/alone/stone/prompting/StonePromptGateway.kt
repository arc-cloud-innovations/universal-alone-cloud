package com.alone.stone.prompting

import android.content.Context
import com.alone.backend.AloneBackendClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Android client gateway bridging to Stone Prompting & Knowledge Intelligence API (Section 45).
 */
class StonePromptGateway(
    private val context: Context,
    private val baseUrl: String = AloneBackendClient.DEFAULT_BASE_URL
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun analyzePrompt(request: PromptRequest): PromptResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("user_id", request.userId)
            put("conversation_id", request.conversationId)
            put("input", request.input)

            val ctxObj = JSONObject().apply {
                request.context.lastTopic?.let { put("last_topic", it) }
                request.context.currentEntity?.let { put("current_entity", it) }
                request.context.previousAnswer?.let { put("previous_answer", it) }
                if (request.context.openApps.isNotEmpty()) {
                    put("open_apps", JSONArray(request.context.openApps))
                }
            }
            put("context", ctxObj)
        }

        try {
            val req = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/stone/prompt/analyze")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val json = JSONObject(body)
                        val topicsArr = json.optJSONArray("topics")
                        val topics = mutableListOf<String>()
                        if (topicsArr != null) {
                            for (i in 0 until topicsArr.length()) {
                                topics.add(topicsArr.getString(i))
                            }
                        }

                        val entitiesArr = json.optJSONArray("entities")
                        val entities = mutableListOf<String>()
                        if (entitiesArr != null) {
                            for (i in 0 until entitiesArr.length()) {
                                entities.add(entitiesArr.getString(i))
                            }
                        }

                        val ambObj = json.optJSONObject("ambiguity")

                        return@withContext PromptResult(
                            promptId = json.optString("prompt_id"),
                            rawInput = json.optString("raw_input", request.input),
                            normalizedInput = json.optString("normalized_input", request.input),
                            intent = json.optString("intent", "QUESTION"),
                            intentConfidence = json.optDouble("intent_confidence", 0.9),
                            topics = topics,
                            entities = entities,
                            knowledgeDepth = json.optString("knowledge_depth", "NORMAL"),
                            freshness = json.optString("freshness", "STABLE"),
                            knowledgeRequired = json.optBoolean("knowledge_required", false),
                            contextRequired = json.optBoolean("context_required", false),
                            researchRequired = json.optBoolean("research_required", false),
                            visionRequired = json.optBoolean("vision_required", false),
                            agentRequired = json.optBoolean("agent_required", false),
                            memoryRequired = json.optBoolean("memory_required", false),
                            reasoningStrategy = json.optString("reasoning_strategy", "DIRECT"),
                            isAmbiguous = ambObj?.optBoolean("is_ambiguous", false) ?: false,
                            clarificationPrompt = ambObj?.optString("clarification_prompt")?.takeIf { it.isNotEmpty() }
                        )
                    }
                }
            }
        } catch (e: Exception) {
            // Local fallback
        }

        PromptResult(
            promptId = "local_${System.currentTimeMillis()}",
            rawInput = request.input,
            normalizedInput = request.input,
            intent = if (request.input.endsWith("?")) "QUESTION" else "CHAT",
            intentConfidence = 0.8
        )
    }
}
