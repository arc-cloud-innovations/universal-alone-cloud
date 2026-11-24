package com.alone.brain

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Remote gateway connecting the Android client to the ALONE Mistral Backend.
 * Section 34, 35, 36, 40:
 * Server-side Mistral model routing without exposing API keys inside the Android APK.
 * Delegates cognitive workloads across the Mistral ecosystem and falls back to LocalBrain
 * if network is unavailable.
 */
class RemoteBrainGateway(
    private val backendBaseUrl: String = MistralConfig.aloneServerUrl,
    private val localFallbackBrain: LocalBrain = LocalBrain(),
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()
) : BrainGateway, StreamingBrain {

    companion object {
        private const val TAG = "RemoteBrainGateway"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    override suspend fun healthCheck(): BrainHealth = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("$backendBaseUrl/v1/ai/models")
                .get()
                .build()

            okHttpClient.newCall(req).execute().use { response ->
                val elapsed = System.currentTimeMillis() - startTime
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: "{}"
                    val modelsCount = try {
                        if (body.trim().startsWith("[")) {
                            JSONArray(body).length()
                        } else {
                            val obj = JSONObject(body)
                            obj.optJSONArray("models")?.length() ?: 3
                        }
                    } catch (_: Exception) { 3 }

                    BrainHealth(
                        healthy = true,
                        activeProvider = "alone_cloud_router",
                        message = "Connected to ALONE Stone 1.0 Cloud Brain ($modelsCount models active)",
                        latencyMs = elapsed
                    )
                } else {
                    BrainHealth(
                        healthy = false,
                        activeProvider = "local_fallback",
                        message = "Backend returned HTTP ${response.code}",
                        latencyMs = elapsed
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Backend unreachable: ${e.message}. Using local fallback.")
            BrainHealth(
                healthy = false,
                activeProvider = "local_fallback",
                message = "Connection failed: ${e.message}",
                latencyMs = System.currentTimeMillis() - startTime
            )
        }
    }

    override suspend fun understand(
        request: UserRequest,
        context: AssistantContext
    ): AgentPlan = withContext(Dispatchers.IO) {
        try {
            val jsonPayload = JSONObject().apply {
                put("task", "agent")
                put("query", request.query)
                put("requires_tools", true)
                put("requires_reasoning", true)
            }

            val req = Request.Builder()
                .url("$backendBaseUrl/v1/ai/route")
                .post(jsonPayload.toString().toRequestBody(JSON_MEDIA))
                .build()

            okHttpClient.newCall(req).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: "{}"
                    val json = JSONObject(body)
                    val selectedModel = json.optString("model", MistralConfig.MODEL_MEDIUM)
                    AgentPlan(
                        isAllowed = true,
                        reason = "Routed to $selectedModel (${json.optString("reason", "")})",
                        steps = listOf("Execute goal via $selectedModel"),
                        targetIntent = json.optString("task", "GENERAL_ASSISTANT"),
                        targetParameter = request.query
                    )
                } else {
                    localFallbackBrain.understand(request, context)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Remote understand failed: ${e.message}. Falling back to local brain.")
            localFallbackBrain.understand(request, context)
        }
    }

    override suspend fun executeConversation(
        request: UserRequest,
        context: AssistantContext
    ): AgentResponse = withContext(Dispatchers.IO) {
        try {
            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", request.query)
                })
            }

            val jsonPayload = JSONObject().apply {
                put("messages", messages)
                put("model", "auto")
                put("task", "chat")
                put("stream", false)
            }

            val req = Request.Builder()
                .url("$backendBaseUrl/v1/ai/chat")
                .post(jsonPayload.toString().toRequestBody(JSON_MEDIA))
                .build()

            okHttpClient.newCall(req).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: "{}"
                    val json = JSONObject(body)
                    val reply = when {
                        json.has("content") -> json.optString("content")
                        json.has("answer") -> json.optString("answer")
                        else -> {
                            val choices = json.optJSONArray("choices")
                            choices?.optJSONObject(0)?.optJSONObject("message")?.optString("content")
                                ?: "Response received from ALONE Cloud Brain."
                        }
                    }
                    AgentResponse(
                        text = reply,
                        requiresConfirmation = false,
                        isError = false
                    )
                } else {
                    localFallbackBrain.executeConversation(request, context)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Remote executeConversation failed: ${e.message}. Falling back to local brain.")
            localFallbackBrain.executeConversation(request, context)
        }
    }

    override fun streamResponse(
        request: UserRequest,
        context: AssistantContext
    ): Flow<String> = stream(request.query, "auto", context)

    override fun stream(
        prompt: String,
        model: String,
        context: AssistantContext
    ): Flow<String> = flow {
        var remoteSucceeded = false
        try {
            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            }

            val jsonPayload = JSONObject().apply {
                put("messages", messages)
                put("model", model)
                put("task", "chat")
                put("stream", true)
            }

            val req = Request.Builder()
                .url("$backendBaseUrl/v1/ai/chat")
                .post(jsonPayload.toString().toRequestBody(JSON_MEDIA))
                .build()

            val call = okHttpClient.newCall(req)
            val response = call.execute()

            if (response.isSuccessful && response.body != null) {
                remoteSucceeded = true
                val reader = BufferedReader(InputStreamReader(response.body!!.byteStream()))
                var line: String? = reader.readLine()
                while (line != null) {
                    val trimmed = line.trim()
                    if (trimmed.startsWith("data: ")) {
                        val rawData = trimmed.substring(6).trim()
                        if (rawData == "[DONE]") break
                        if (!rawData.startsWith("[ERROR]")) {
                            val token = try {
                                val j = JSONObject(rawData)
                                val c = j.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")?.optString("content")
                                c ?: j.optString("token", rawData)
                            } catch (_: Exception) {
                                rawData
                            }
                            if (token.isNotEmpty()) {
                                emit(token)
                            }
                        }
                    }
                    line = reader.readLine()
                }
                reader.close()
                response.close()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Remote stream failed: ${e.message}. Switching to local stream fallback.")
        }

        if (!remoteSucceeded) {
            localFallbackBrain.streamResponse(UserRequest(prompt), context).collect { emit(it) }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun moderate(text: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonPayload = JSONObject().apply { put("text", text) }
            val req = Request.Builder()
                .url("$backendBaseUrl/v1/ai/moderate")
                .post(jsonPayload.toString().toRequestBody(JSON_MEDIA))
                .build()

            okHttpClient.newCall(req).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: "{}"
                    val json = JSONObject(body)
                    json.optBoolean("is_safe", true)
                } else {
                    true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Moderation check failed: ${e.message}. Permissive fallback.")
            true
        }
    }

    override suspend fun embed(text: String, isCode: Boolean): List<Float> = withContext(Dispatchers.IO) {
        try {
            val inputs = JSONArray().apply { put(text) }
            val jsonPayload = JSONObject().apply {
                put("inputs", inputs)
                put("is_code", isCode)
            }
            val req = Request.Builder()
                .url("$backendBaseUrl/v1/ai/embeddings")
                .post(jsonPayload.toString().toRequestBody(JSON_MEDIA))
                .build()

            okHttpClient.newCall(req).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: "{}"
                    val json = JSONObject(body)
                    val vectors = json.optJSONArray("vectors")
                    if (vectors != null && vectors.length() > 0) {
                        val firstVec = vectors.getJSONArray(0)
                        val floatList = mutableListOf<Float>()
                        for (i in 0 until firstVec.length()) {
                            floatList.add(firstVec.getDouble(i).toFloat())
                        }
                        return@withContext floatList
                    }
                }
            }
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "Embeddings generation failed: ${e.message}")
            emptyList()
        }
    }
}
