package com.alone.cloud

import android.content.Context
import android.util.Log
import com.alone.assistant.digital.AssistantChatTurn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared singleton client connecting all ALONE Android modules to the
 * Supabase Cloud Antigravity Bridge.
 */
class AntigravityCloudClient private constructor(private val appContext: Context) {

    companion object {
        private const val TAG = "AgyCloudClient"
        const val SUPABASE_URL = "https://rikhxcqwtnljurvrulyv.supabase.co"
        const val API_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJpa2h4Y3F3dG5sanVydnJ1bHl2Iiwicm9sZSI6InNlcnZpY2Vfcm9sZSIsImlhdCI6MTc5MDU1NjkxOCwiZXhwIjoyMTA2MTMyOTE4fQ.2YvdpBBNn3RT7HqGbarGbpw32H7FJ1kEBgg3gFmcmz8"
        const val WORKER_ID = "worker_mac_alone_host"

        @Volatile
        private var instance: AntigravityCloudClient? = null

        fun getInstance(context: Context): AntigravityCloudClient {
            return instance ?: synchronized(this) {
                instance ?: AntigravityCloudClient(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow(AntigravityConnectionState())
    val connectionState: StateFlow<AntigravityConnectionState> = _connectionState.asStateFlow()

    init {
        refreshStatusInBackground()
    }

    fun refreshStatusInBackground() {
        scope.launch {
            fetchWorkerStatus()
        }
    }

    /**
     * Probes Supabase Cloud for live Mac worker status, with automatic fallback
     * to local bridge endpoints (127.0.0.1:8000, 192.168.1.5:8000) if offline.
     */
    suspend fun fetchWorkerStatus(): AntigravityConnectionState = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var state: AntigravityConnectionState? = null

        // 1. Primary: Query Supabase Cloud automation_workers
        try {
            val url = URL("$SUPABASE_URL/rest/v1/automation_workers?worker_id=eq.$WORKER_ID&select=*")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("apikey", API_KEY)
                setRequestProperty("Authorization", "Bearer $API_KEY")
            }
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                if (arr.length() > 0) {
                    val w = arr.getJSONObject(0)
                    val status = w.optString("status", "ONLINE")
                    val agyVersion = w.optString("agy_cli_version", "1.5.14")
                    val workspace = w.optString("active_workspace", "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE")
                    val meta = w.optJSONObject("metadata")
                    val latency = System.currentTimeMillis() - startTime

                    state = AntigravityConnectionState(
                        isOnline = status in listOf("ONLINE", "BUSY"),
                        cliInstalled = meta?.optBoolean("cli_installed", true) ?: true,
                        cliVersion = agyVersion,
                        executable = meta?.optString("executable", "/Users/revengecompany/.local/bin/agy") ?: "/Users/revengecompany/.local/bin/agy",
                        bridgeStatus = if (status == "BUSY") "BUSY (Executing)" else "ONLINE (Supabase Cloud)",
                        latencyMs = latency,
                        activeWorkspace = workspace,
                        lastSyncTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
                        processRunning = true,
                        error = null
                    )
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Cloud worker query skipped: ${e.message}")
        }

        // 2. Secondary: Fallback to local port 8000 if cloud query returned no worker
        if (state == null) {
            val localEndpoints = listOf(
                "http://127.0.0.1:8000/health",
                "http://192.168.1.5:8000/health",
                "http://10.0.2.2:8000/health"
            )
            for (ep in localEndpoints) {
                try {
                    val url = URL(ep)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 1500
                        readTimeout = 1500
                        requestMethod = "GET"
                    }
                    if (conn.responseCode == 200) {
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        val json = JSONObject(text)
                        val agy = json.optJSONObject("antigravity")
                        val latency = System.currentTimeMillis() - startTime
                        state = AntigravityConnectionState(
                            isOnline = true,
                            cliInstalled = agy?.optBoolean("cli_installed", true) ?: true,
                            cliVersion = agy?.optString("cli_version", "1.5.14") ?: "1.5.14",
                            executable = agy?.optString("executable", "/Users/revengecompany/.local/bin/agy") ?: "/Users/revengecompany/.local/bin/agy",
                            bridgeStatus = "CONNECTED (Local)",
                            latencyMs = latency,
                            activeWorkspace = "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE",
                            lastSyncTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
                            processRunning = agy?.optBoolean("process_running", false) ?: false,
                            error = null
                        )
                        break
                    }
                } catch (_: Exception) {}
            }
        }

        val resolved = state ?: AntigravityConnectionState(
            isOnline = false,
            cliInstalled = false,
            cliVersion = "Offline",
            executable = "",
            bridgeStatus = "OFFLINE",
            latencyMs = System.currentTimeMillis() - startTime,
            activeWorkspace = "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE",
            lastSyncTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
            processRunning = false,
            error = "Bridge not reachable"
        )
        _connectionState.value = resolved
        resolved
    }

    /**
     * Submits an automation task directly to Supabase Cloud `public.automation_tasks`.
     * Returns Result with taskId on success.
     */
    suspend fun submitTask(
        goal: String,
        projectId: String = "alone-core",
        branchName: String = "main",
        userId: String? = null,
        triggerSource: String = "USER_VOICE"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val newTaskId = "task_cloud_${System.currentTimeMillis()}"
            val nowMs = System.currentTimeMillis()
            val payload = JSONObject().apply {
                put("task_id", newTaskId)
                if (!userId.isNullOrBlank()) put("user_id", userId)
                put("project_id", projectId)
                put("goal", goal.trim())
                put("branch_name", branchName)
                put("status", "PENDING")
                put("trigger_source", triggerSource)
                put("created_at_ms", nowMs)
                put("updated_at_ms", nowMs)
            }

            val url = URL("$SUPABASE_URL/rest/v1/automation_tasks")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 8000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", API_KEY)
                setRequestProperty("Authorization", "Bearer $API_KEY")
                setRequestProperty("Prefer", "return=representation")
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }

            if (conn.responseCode in 200..299) {
                Result.success(newTaskId)
            } else {
                val err = conn.errorStream?.bufferedReader()?.readText() ?: "HTTP ${conn.responseCode}"
                Result.failure(Exception("Supabase Task Insert Failed: $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Polls status and result_summary of a specific task.
     */
    suspend fun getTaskStatus(taskId: String): Pair<String, String?> = withContext(Dispatchers.IO) {
        try {
            val url = URL("$SUPABASE_URL/rest/v1/automation_tasks?task_id=eq.$taskId&select=status,result_summary")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("apikey", API_KEY)
                setRequestProperty("Authorization", "Bearer $API_KEY")
            }
            if (conn.responseCode in 200..299) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(text)
                if (arr.length() > 0) {
                    val obj = arr.getJSONObject(0)
                    val st = obj.optString("status", "RUNNING")
                    val sum = obj.optString("result_summary").ifBlank { null }
                    return@withContext Pair(st, sum)
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Task status query error: ${e.message}")
        }
        Pair("UNKNOWN", null)
    }

    /**
     * Fetches structured chronological execution steps emitted for a task.
     */
    suspend fun fetchTaskSteps(taskId: String): List<AntigravityAgentStep> = withContext(Dispatchers.IO) {
        val steps = mutableListOf<AntigravityAgentStep>()
        try {
            val url = URL("$SUPABASE_URL/rest/v1/automation_task_events?task_id=eq.$taskId&order=timestamp_ms.asc")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("apikey", API_KEY)
                setRequestProperty("Authorization", "Bearer $API_KEY")
            }
            if (conn.responseCode in 200..299) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(text)
                for (i in 0 until arr.length()) {
                    val ev = arr.getJSONObject(i)
                    val evId = ev.optString("event_id", java.util.UUID.randomUUID().toString())
                    val evType = ev.optString("event_type", "STATUS").uppercase()
                    val msg = ev.optString("message", "")
                    val dataObj = ev.optJSONObject("data")
                    val ts = ev.optLong("timestamp_ms", System.currentTimeMillis())

                    val stepType = when {
                        evType.contains("TOOL") -> AgentStepType.TOOL_CALL
                        evType.contains("COMMAND") || msg.startsWith("$") -> AgentStepType.COMMAND_RUN
                        evType.contains("DIFF") -> AgentStepType.DIFF_UPDATE
                        evType.contains("THINK") -> AgentStepType.THOUGHT
                        evType.contains("VERIF") -> AgentStepType.VERIFICATION
                        else -> AgentStepType.STATUS
                    }

                    val detail = dataObj?.let { d ->
                        d.optString("output").ifBlank {
                            d.optString("command").ifBlank {
                                d.optString("raw", "")
                            }
                        }
                    } ?: ""

                    if (msg.isNotBlank()) {
                        steps.add(
                            AntigravityAgentStep(
                                id = evId,
                                type = stepType,
                                title = msg,
                                detail = detail,
                                timestampMs = ts,
                                isExpanded = detail.isNotBlank()
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Error fetching structured steps: ${e.message}")
        }
        steps
    }

    /**
     * Fetches verification report and git diff statistics for a task.
     */
    suspend fun fetchVerificationReport(taskId: String): AntigravityArtifact? = withContext(Dispatchers.IO) {
        try {
            val url = URL("$SUPABASE_URL/rest/v1/automation_verification_reports?task_id=eq.$taskId&select=*&limit=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("apikey", API_KEY)
                setRequestProperty("Authorization", "Bearer $API_KEY")
            }
            if (conn.responseCode in 200..299) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(text)
                if (arr.length() > 0) {
                    val rep = arr.getJSONObject(0)
                    val passed = rep.optBoolean("passed", true)
                    val added = rep.optInt("diff_lines_added", 0)
                    val removed = rep.optInt("diff_lines_removed", 0)
                    val output = rep.optString("test_suite_output", "All tests and builds verified.")
                    return@withContext AntigravityArtifact(
                        title = if (passed) "Task Verification Report (Verified)" else "Task Execution Report (Failed)",
                        summary = output,
                        filePath = "alone_antigravity_verification_$taskId.md",
                        linesAdded = added,
                        linesRemoved = removed,
                        status = if (passed) "VERIFIED" else "FAILED"
                    )
                }
            }
        } catch (_: Exception) {}
        null
    }

    /**
     * Streams live task progression using a cold Flow polling events every 450ms.
     */
    fun streamTaskProgress(taskId: String) = kotlinx.coroutines.flow.flow {
        var isFinished = false
        var attempts = 0
        val maxAttempts = 240 // up to 120 seconds timeout

        while (!isFinished && attempts < maxAttempts) {
            attempts++
            val (status, rawSummary) = getTaskStatus(taskId)
            val steps = fetchTaskSteps(taskId)
            val finished = status in listOf("SUCCEEDED", "FAILED", "COMPLETED")
            val artifact = if (finished) fetchVerificationReport(taskId) else null

            // If summary is blank, derive from result steps
            val summary = rawSummary?.ifBlank { null }
                ?: steps.lastOrNull { it.title.isNotBlank() && !it.title.startsWith("automation.task") }?.title
                ?: artifact?.summary

            emit(
                AntigravityTaskProgress(
                    taskId = taskId,
                    status = status,
                    steps = steps,
                    finalSummary = summary,
                    artifact = artifact,
                    isFinished = finished
                )
            )

            if (finished) {
                isFinished = true
                break
            }
            kotlinx.coroutines.delay(500)
        }
    }

    /**
     * Fetches chronological events emitted for a task (simple text list).
     */
    suspend fun getTaskEvents(taskId: String): List<String> = withContext(Dispatchers.IO) {
        val steps = mutableListOf<String>()
        try {
            val url = URL("$SUPABASE_URL/rest/v1/automation_task_events?task_id=eq.$taskId&order=timestamp_ms.asc")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("apikey", API_KEY)
                setRequestProperty("Authorization", "Bearer $API_KEY")
            }
            if (conn.responseCode in 200..299) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(text)
                for (i in 0 until arr.length()) {
                    val ev = arr.getJSONObject(i)
                    val msg = ev.optString("message", "")
                    val evType = ev.optString("event_type", "")
                    if (msg.isNotBlank() && !steps.contains(msg)) {
                        steps.add(if (evType.isNotBlank()) "$evType: $msg" else msg)
                    }
                }
            }
        } catch (_: Exception) {}
        steps
    }

    /**
     * Fetches the live turns from the active Antigravity IDE chat session.
     */
    suspend fun fetchIdeSessionTurns(): List<AssistantChatTurn> = withContext(Dispatchers.IO) {
        val turns = mutableListOf<AssistantChatTurn>()
        try {
            val url = URL("$SUPABASE_URL/rest/v1/automation_task_events?task_id=eq.ide_active_session&order=timestamp_ms.asc")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("apikey", API_KEY)
                setRequestProperty("Authorization", "Bearer $API_KEY")
            }
            if (conn.responseCode in 200..299) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(text)
                var currentSteps = mutableListOf<AntigravityAgentStep>()
                for (i in 0 until arr.length()) {
                    val ev = arr.getJSONObject(i)
                    val evId = ev.optString("event_id")
                    val evType = ev.optString("event_type")
                    val msg = ev.optString("message", "")
                    val ts = ev.optLong("timestamp_ms", System.currentTimeMillis())
                    val dataObj = ev.optJSONObject("data")

                    when (evType) {
                        "IDE_USER" -> {
                            turns.add(
                                AssistantChatTurn(
                                    id = evId,
                                    role = "user",
                                    content = msg,
                                    modelName = "User Request",
                                    timestampMs = ts
                                )
                            )
                            currentSteps = mutableListOf()
                        }
                        "TOOL_CALL" -> {
                            val toolName = dataObj?.optString("tool") ?: msg
                            currentSteps.add(
                                AntigravityAgentStep(
                                    id = evId,
                                    type = AgentStepType.TOOL_CALL,
                                    title = if (msg.isNotBlank()) msg else "Tool: $toolName",
                                    detail = "Antigravity IDE execution step",
                                    timestampMs = ts
                                )
                            )
                        }
                        "IDE_AGENT" -> {
                            turns.add(
                                AssistantChatTurn(
                                    id = evId,
                                    role = "assistant",
                                    content = msg,
                                    modelName = "Google Antigravity agy v1.5.14",
                                    actionLabel = "IDE_MIRROR",
                                    taskId = "ide_active_session",
                                    status = AntigravityTurnStatus.COMPLETED,
                                    steps = currentSteps.toList(),
                                    latencyMs = 120L,
                                    timestampMs = ts
                                )
                            )
                            currentSteps = mutableListOf()
                        }
                    }
                }
                if (currentSteps.isNotEmpty()) {
                    turns.add(
                        AssistantChatTurn(
                            id = "ide_active_streaming",
                            role = "assistant",
                            content = "Antigravity IDE Agent is executing tasks on macOS host...",
                            modelName = "Google Antigravity agy v1.5.14",
                            actionLabel = "IDE_MIRROR",
                            taskId = "ide_active_session",
                            status = AntigravityTurnStatus.STREAMING,
                            steps = currentSteps.toList(),
                            latencyMs = 95L
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching IDE session turns: ${e.message}")
        }
        turns
    }

    /**
     * Streams live IDE turns in real-time using a polling Flow.
     */
    fun streamIdeSessionTurns() = kotlinx.coroutines.flow.flow {
        while (true) {
            val turns = fetchIdeSessionTurns()
            if (turns.isNotEmpty()) {
                emit(turns)
            }
            kotlinx.coroutines.delay(1200)
        }
    }
}
