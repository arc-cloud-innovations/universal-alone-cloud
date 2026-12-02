package com.alone.chat

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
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
 * Resilient OkHttp client for communicating with local or network Ollama instances.
 * Default target: http://10.0.2.2:11434 (Android emulator) or http://localhost:11434.
 */
class OllamaClient(
    var baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = defaultClient()
) {
    companion object {
        private const val TAG = "OllamaClient"
        const val DEFAULT_BASE_URL = "https://aloneengine.vercel.app"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private fun defaultClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(180, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }
    }

    /**
     * Checks if the Ollama daemon is reachable and whether target model exists.
     */
    suspend fun checkHealth(targetModel: String? = null): Pair<OllamaHealth, String> = withContext(Dispatchers.IO) {
        val versionUrl = "${baseUrl.trimEnd('/')}/api/version"
        try {
            val req = Request.Builder().url(versionUrl).get().build()
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Pair(OllamaHealth.REQUEST_FAILED, "Ollama returned HTTP ${response.code}")
                }
            }

            if (!targetModel.isNullOrBlank()) {
                val models = listModels()
                val found = models.any { it.name.equals(targetModel, ignoreCase = true) || it.name.startsWith(targetModel, ignoreCase = true) }
                if (!found && models.isNotEmpty()) {
                    return@withContext Pair(OllamaHealth.MODEL_NOT_FOUND, "Model '$targetModel' not found in Ollama (${models.size} models available)")
                }
            }

            Pair(OllamaHealth.OLLAMA_AVAILABLE, "Ollama online and ready")
        } catch (e: Exception) {
            Log.w(TAG, "Health check failed at $versionUrl: ${e.message}")
            Pair(OllamaHealth.OLLAMA_UNAVAILABLE, "ALONE's local model isn't available right now. Start Ollama and try again.")
        }
    }

    /**
     * Discovers all models installed on the local Ollama instance (/api/tags).
     */
    suspend fun listModels(): List<OllamaModel> = withContext(Dispatchers.IO) {
        val tagsUrl = "${baseUrl.trimEnd('/')}/api/tags"
        val result = mutableListOf<OllamaModel>()
        try {
            val req = Request.Builder().url(tagsUrl).get().build()
            client.newCall(req).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val json = JSONObject(body)
                    val array = json.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until array.length()) {
                        val m = array.getJSONObject(i)
                        val name = m.optString("name")
                        val modifiedAt = m.optString("modified_at")
                        val size = m.optLong("size", 0L)
                        val digest = m.optString("digest")
                        val details = m.optJSONObject("details")
                        val family = details?.optString("family")

                        val caps = mutableSetOf(ModelRole.GENERAL_CHAT)
                        val lower = name.lowercase()
                        if (lower.contains("code") || lower.contains("deepseek-coder") || lower.contains("starcoder")) {
                            caps.add(ModelRole.CODING)
                        }
                        if (lower.contains("r1") || lower.contains("reason") || lower.contains("qwq") || lower.contains("o1")) {
                            caps.add(ModelRole.REASONING)
                        }
                        if (lower.contains("vision") || lower.contains("llava") || lower.contains("bakllava") || lower.contains("minicpm")) {
                            caps.add(ModelRole.VISION)
                        }
                        if (lower.contains("embed") || lower.contains("bge") || lower.contains("nomic")) {
                            caps.add(ModelRole.EMBEDDING)
                        }

                        result.add(
                            OllamaModel(
                                name = name,
                                modifiedAt = modifiedAt,
                                sizeBytes = size,
                                digest = digest,
                                family = family,
                                capabilities = caps
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error listing models from Ollama: ${e.message}")
        }
        result
    }

    /**
     * Streams chat responses from /api/chat line-by-line as a Kotlin Flow of StreamEvents.
     */
    fun chatStream(
        model: String,
        messages: List<Map<String, String>>,
        temperature: Float = 0.7f,
        format: String? = null
    ): Flow<StreamEvent> = callbackFlow {
        trySend(StreamEvent.Start)

        val payload = JSONObject().apply {
            put("model", model)
            put("stream", true)
            if (format != null) {
                put("format", format)
            }
            put("options", JSONObject().apply {
                put("temperature", temperature.toDouble())
            })
            val msgArray = JSONArray()
            for (m in messages) {
                msgArray.put(JSONObject().apply {
                    put("role", m["role"] ?: "user")
                    put("content", m["content"] ?: "")
                })
            }
            put("messages", msgArray)
        }

        val chatUrl = "${baseUrl.trimEnd('/')}/api/chat"
        val request = Request.Builder()
            .url(chatUrl)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = client.newCall(request)

        val accumulated = StringBuilder()

        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        trySend(StreamEvent.Error("Ollama returned HTTP ${response.code}"))
                        close()
                        return@use
                    }

                    val source = response.body?.byteStream() ?: run {
                        trySend(StreamEvent.Error("Empty response body from Ollama"))
                        close()
                        return@use
                    }

                    BufferedReader(InputStreamReader(source)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val l = line?.trim() ?: continue
                            if (l.isEmpty()) continue
                            try {
                                val obj = JSONObject(l)
                                val msgObj = obj.optJSONObject("message")
                                val token = msgObj?.optString("content", "") ?: ""
                                val done = obj.optBoolean("done", false)

                                if (token.isNotEmpty()) {
                                    accumulated.append(token)
                                    trySend(StreamEvent.Token(token, accumulated.toString()))
                                }

                                if (done) {
                                    val evalCount = obj.optInt("eval_count", 0)
                                    trySend(StreamEvent.Complete(accumulated.toString(), evalCount))
                                    close()
                                    return@use
                                }
                            } catch (e: Exception) {
                                Log.d(TAG, "Line parse skip: ${e.message}")
                            }
                        }
                    }
                    trySend(StreamEvent.Complete(accumulated.toString()))
                    close()
                }
            } catch (e: CancellationException) {
                call.cancel()
                trySend(StreamEvent.Cancelled)
                close()
            } catch (e: Exception) {
                if (!call.isCanceled()) {
                    trySend(StreamEvent.Error(e.message ?: "Ollama streaming failure", e))
                }
                close()
            }
        }

        awaitClose {
            job.cancel()
            call.cancel()
        }
    }
}
