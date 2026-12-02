package com.alone.stone.gateway

import android.content.Context
import android.util.Log
import com.alone.brain.StoneConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class RequestSource {
    CHAT,
    VOICE,
    SYSTEM,
    SCREEN,
    NOTIFICATION,
    AUTOMATION
}

enum class ResponseType {
    TEXT,
    TASK,
    ACTION,
    RESEARCH,
    VISION,
    CONFIRMATION,
    ERROR,
    STREAM
}

data class ScreenContext(
    val packageName: String? = null,
    val appName: String? = null,
    val elementsSummary: String? = null
)

data class VoiceContext(
    val language: String = "en",
    val isHotword: Boolean = false
)

data class TaskContext(
    val taskId: String,
    val goal: String
)

data class ProjectContext(
    val projectId: String,
    val name: String
)

data class StoneAction(
    val actionId: String = UUID.randomUUID().toString(),
    val type: String,
    val target: String? = null,
    val arguments: Map<String, Any?> = emptyMap(),
    val risk: String = "LOW_RISK",
    val requiresConfirmation: Boolean = false
)

data class StoneError(
    val code: String,
    val message: String
)

data class StoneRequest(
    val requestId: String = UUID.randomUUID().toString(),
    val userId: String? = "default_user",
    val conversationId: String? = "default_conversation",
    val input: String,
    val source: RequestSource = RequestSource.CHAT,
    val screenContext: ScreenContext? = null,
    val voiceContext: VoiceContext? = null,
    val activeTask: TaskContext? = null,
    val projectContext: ProjectContext? = null
)

data class StoneResponse(
    val responseId: String = UUID.randomUUID().toString(),
    val type: ResponseType = ResponseType.TEXT,
    val text: String? = null,
    val taskId: String? = null,
    val actions: List<StoneAction> = emptyList(),
    val requiresConfirmation: Boolean = false,
    val completed: Boolean = true,
    val error: StoneError? = null
)

sealed class StoneEvent {
    data class Status(val message: String) : StoneEvent()
    data class Token(val text: String) : StoneEvent()
    data class ActionPlan(val actions: List<StoneAction>) : StoneEvent()
    data class Complete(val response: StoneResponse) : StoneEvent()
    data class Error(val message: String) : StoneEvent()
}

/**
 * Single entry point from ALONE into the Stone Intelligence stack (Section 5).
 */
interface StoneGateway {
    suspend fun process(request: StoneRequest): StoneResponse
    suspend fun stream(request: StoneRequest): Flow<StoneEvent>
}

/**
 * Default production implementation connecting to Stone backend API (/api/stone/process) (Section 5, 8).
 */
class DefaultStoneGateway(
    private val context: Context,
    private val baseUrl: String = StoneConfig.aloneServerUrl
) : StoneGateway {

    companion object {
        private const val TAG = "StoneGateway"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun process(request: StoneRequest): StoneResponse = withContext(Dispatchers.IO) {
        val endpoint = "$baseUrl/api/stone/process"
        try {
            val jsonBody = JSONObject().apply {
                put("request_id", request.requestId)
                put("user_id", request.userId)
                put("conversation_id", request.conversationId)
                put("input", request.input)
                put("source", request.source.name)

                if (request.screenContext != null) {
                    put("screen_context", JSONObject().apply {
                        put("package_name", request.screenContext.packageName)
                        put("app_name", request.screenContext.appName)
                    })
                }

                if (request.projectContext != null) {
                    put("project_context", JSONObject().apply {
                        put("project_id", request.projectContext.projectId)
                        put("name", request.projectContext.name)
                    })
                }
            }

            val httpRequest = Request.Builder()
                .url(endpoint)
                .post(jsonBody.toString().toRequestBody(JSON_MEDIA))
                .build()

            val response = httpClient.newCall(httpRequest).execute()
            if (!response.isSuccessful) {
                Log.w(TAG, "Backend call failed with HTTP ${response.code}, falling back to local heuristic")
                return@withContext fallbackLocalProcess(request)
            }

            val bodyStr = response.body?.string() ?: return@withContext fallbackLocalProcess(request)
            parseStoneResponse(bodyStr)
        } catch (e: Exception) {
            Log.w(TAG, "Exception calling Stone backend: ${e.message}, using local fallback")
            fallbackLocalProcess(request)
        }
    }

    override suspend fun stream(request: StoneRequest): Flow<StoneEvent> = flow {
        emit(StoneEvent.Status("Stone is analyzing request..."))
        val res = process(request)
        if (res.actions.isNotEmpty()) {
            emit(StoneEvent.ActionPlan(res.actions))
        }
        if (!res.text.isNullOrBlank()) {
            emit(StoneEvent.Token(res.text))
        }
        emit(StoneEvent.Complete(res))
    }

    private fun parseStoneResponse(jsonStr: String): StoneResponse {
        return try {
            val json = JSONObject(jsonStr)
            val typeStr = json.optString("type", "TEXT")
            val type = try {
                ResponseType.valueOf(typeStr.uppercase())
            } catch (e: Exception) {
                ResponseType.TEXT
            }

            val text = json.optString("text")?.takeIf { it.isNotEmpty() }
            val taskId = json.optString("task_id")?.takeIf { it.isNotEmpty() }
            val requiresConf = json.optBoolean("requires_confirmation", false)
            val completed = json.optBoolean("completed", true)

            val actionsList = mutableListOf<StoneAction>()
            val actionsArray = json.optJSONArray("actions")
            if (actionsArray != null) {
                for (i in 0 until actionsArray.length()) {
                    val actObj = actionsArray.getJSONObject(i)
                    val argsMap = mutableMapOf<String, Any?>()
                    val argsJson = actObj.optJSONObject("arguments")
                    if (argsJson != null) {
                        for (k in argsJson.keys()) {
                            argsMap[k] = argsJson.get(k)
                        }
                    }

                    actionsList.add(
                        StoneAction(
                            actionId = actObj.optString("action_id", UUID.randomUUID().toString()),
                            type = actObj.optString("type", "UNKNOWN"),
                            target = actObj.optString("target")?.takeIf { it.isNotEmpty() },
                            arguments = argsMap,
                            risk = actObj.optString("risk", "LOW_RISK"),
                            requiresConfirmation = actObj.optBoolean("requires_confirmation", false)
                        )
                    )
                }
            }

            StoneResponse(
                type = type,
                text = text,
                taskId = taskId,
                actions = actionsList,
                requiresConfirmation = requiresConf,
                completed = completed
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing Stone response: ${e.message}")
            StoneResponse(
                type = ResponseType.TEXT,
                text = "Processed request.",
                completed = true
            )
        }
    }

    private fun fallbackLocalProcess(request: StoneRequest): StoneResponse {
        val input = request.input.trim()
        val lower = input.lowercase()

        // 1. App launching
        if (lower.startsWith("open ") || lower.startsWith("launch ")) {
            val app = input.substringAfter(" ").trim()
            return StoneResponse(
                type = ResponseType.ACTION,
                text = "Opening $app...",
                actions = listOf(
                    StoneAction(
                        type = "OPEN_APP",
                        target = app,
                        arguments = mapOf("app_name" to app)
                    )
                ),
                completed = true
            )
        }

        // 2. System navigation
        if (lower == "go home" || lower == "home") {
            return StoneResponse(
                type = ResponseType.ACTION,
                text = "Going home.",
                actions = listOf(StoneAction(type = "HOME")),
                completed = true
            )
        }
        if (lower == "go back" || lower == "back") {
            return StoneResponse(
                type = ResponseType.ACTION,
                text = "Going back.",
                actions = listOf(StoneAction(type = "BACK")),
                completed = true
            )
        }

        // 3. Screen inspection
        if (lower.contains("on my screen") || lower.contains("what's on my screen")) {
            return StoneResponse(
                type = ResponseType.VISION,
                text = "Observing your screen...",
                actions = listOf(StoneAction(type = "READ_SCREEN")),
                completed = true
            )
        }

        return StoneResponse(
            type = ResponseType.TEXT,
            text = "I received your request: '$input'.",
            completed = true
        )
    }
}
