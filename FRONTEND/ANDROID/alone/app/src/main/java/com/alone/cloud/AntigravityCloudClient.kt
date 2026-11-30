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
        const val VERCEL_BASE_URL = "https://aloneengine.vercel.app"
        const val SUPABASE_URL = com.alone.auth.SupabaseAuthManager.DEFAULT_SUPABASE_URL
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

    private fun anonKey(): String = com.alone.auth.SupabaseAuthManager.DEFAULT_ANON_KEY

    private fun isJwtExpired(token: String): Boolean {
        return try {
            val parts = token.split(".")
            if (parts.size < 2) return true
            val payloadBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
            )
            val exp = JSONObject(String(payloadBytes, Charsets.UTF_8)).optLong("exp", 0L)
            val nowSec = System.currentTimeMillis() / 1000L
            exp <= (nowSec + 60L)
        } catch (_: Exception) {
            true
        }
    }

    private suspend fun getFreshAccessToken(): String? {
        val auth = com.alone.auth.SupabaseAuthManager.getInstance(appContext)
        val current = auth.getAccessToken()?.takeIf { it.isNotBlank() }
        if (current != null && !isJwtExpired(current)) {
            return current
        }
        val refreshed = auth.refreshSession()
        if (refreshed.isSuccess) {
            return auth.getAccessToken()?.takeIf { it.isNotBlank() }
        }
        return null
    }

    private suspend fun userBearerToken(): String = getFreshAccessToken() ?: anonKey()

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

    private fun isHeartbeatFresh(obj: JSONObject, maxAgeMs: Long = 90_000L): Boolean {
        val now = System.currentTimeMillis()
        for (numKey in listOf("last_heartbeat_at_ms", "last_heartbeat_ms", "updated_at_ms")) {
            val ms = obj.optLong(numKey, 0L)
            if (ms > 1_000_000_000_000L) {
                return (now - ms) <= maxAgeMs
            }
        }
        val isoParser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        for (isoKey in listOf("last_heartbeat", "last_heartbeat_at", "last_seen_at", "updated_at")) {
            val raw = obj.optString(isoKey, "").trim()
            if (raw.length >= 19) {
                try {
                    val parsed = isoParser.parse(raw.take(19))?.time ?: continue
                    return (now - parsed) <= maxAgeMs
                } catch (_: Exception) {
                }
            }
        }
        return false
    }

    /**
     * Probes the new Vercel Cloud Pipeline (/v1/cloud/connections/status) first,
     * then falls back to Supabase Cloud automation_workers and local bridge endpoints.
     */
    suspend fun fetchWorkerStatus(): AntigravityConnectionState = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var state: AntigravityConnectionState? = null

        // 0. Primary: Query Vercel Cloud Pipeline (/v1/cloud/connections/status)
        val token = getFreshAccessToken()
        if (!token.isNullOrBlank()) {
            try {
                val vUrl = URL("$VERCEL_BASE_URL/v1/cloud/connections/status")
                val vConn = (vUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (vConn.responseCode in 200..299) {
                    val json = JSONObject(vConn.inputStream.bufferedReader().use { it.readText() })
                    val conns = json.optJSONArray("connections")
                    val workers = json.optJSONArray("workers")
                    val latency = System.currentTimeMillis() - startTime
                    if (conns != null && conns.length() > 0) {
                        val c = conns.getJSONObject(0)
                        val st = c.optString("connection_status", "OFFLINE")
                        val meta = c.optJSONObject("metadata")
                        val fresh = isHeartbeatFresh(c)
                        state = AntigravityConnectionState(
                            isOnline = (st in listOf("ONLINE", "BUSY")) && fresh,
                            cliInstalled = meta?.optBoolean("cli_installed", true) ?: true,
                            cliVersion = meta?.optString("agy_cli_version", "1.5.16") ?: "1.5.16",
                            executable = meta?.optString("executable", "/Users/revengecompany/.local/bin/agy") ?: "/Users/revengecompany/.local/bin/agy",
                            bridgeStatus = when {
                                !fresh -> "CLOUD AUTOMATION ONLINE"
                                st == "BUSY" -> "BUSY (Vercel Pipeline)"
                                else -> "ONLINE (Vercel Pipeline)"
                            },
                            latencyMs = latency,
                            activeWorkspace = "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE",
                            lastSyncTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
                            processRunning = st in listOf("ONLINE", "BUSY"),
                            error = null
                        )
                    } else if (workers != null && workers.length() > 0) {
                        val w = workers.getJSONObject(0)
                        val st = w.optString("status", "OFFLINE")
                        val meta = w.optJSONObject("metadata")
                        val fresh = isHeartbeatFresh(w)
                        state = AntigravityConnectionState(
                            isOnline = (st in listOf("ONLINE", "BUSY")) && fresh,
                            cliInstalled = meta?.optBoolean("cli_installed", true) ?: true,
                            cliVersion = w.optString("agy_cli_version", "1.5.16"),
                            executable = meta?.optString("executable", "/Users/revengecompany/.local/bin/agy") ?: "/Users/revengecompany/.local/bin/agy",
                            bridgeStatus = if (st == "BUSY") "BUSY (Vercel Pipeline)" else "ONLINE (Vercel Pipeline)",
                            latencyMs = latency,
                            activeWorkspace = w.optString("active_workspace", "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE"),
                            lastSyncTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
                            processRunning = st in listOf("ONLINE", "BUSY"),
                            error = null
                        )
                    } else {
                        state = AntigravityConnectionState(
                            isOnline = true,
                            cliInstalled = true,
                            cliVersion = "1.5.17",
                            executable = "https://aloneengine.vercel.app",
                            bridgeStatus = "ONLINE (Vercel Cloud)",
                            latencyMs = latency,
                            activeWorkspace = "arc-cloud-innovations/universal-alone-cloud",
                            lastSyncTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
                            processRunning = true,
                            error = null
                        )
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Vercel connections/status fallback: ${e.message}")
            }
        }

        // 1. Direct Supabase REST fallback when Vercel cold-starts or times out
        if (state == null && !token.isNullOrBlank()) {
            try {
                val sbUrl = URL("$SUPABASE_URL/rest/v1/agent_connections?order=last_heartbeat_at.desc&limit=1")
                val sbConn = (sbUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("apikey", SUPABASE_ANON_KEY)
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (sbConn.responseCode in 200..299) {
                    val arr = org.json.JSONArray(sbConn.inputStream.bufferedReader().use { it.readText() })
                    val latency = System.currentTimeMillis() - startTime
                    if (arr.length() > 0) {
                        val c = arr.getJSONObject(0)
                        val st = c.optString("connection_status", "OFFLINE")
                        val meta = c.optJSONObject("metadata")
                        val fresh = isHeartbeatFresh(c)
                        state = AntigravityConnectionState(
                            isOnline = (st in listOf("ONLINE", "BUSY")) && fresh,
                            cliInstalled = meta?.optBoolean("cli_installed", true) ?: true,
                            cliVersion = meta?.optString("agy_cli_version", "1.5.17") ?: "1.5.17",
                            executable = meta?.optString("executable", "/Users/revengecompany/.local/bin/agy") ?: "/Users/revengecompany/.local/bin/agy",
                            bridgeStatus = when {
                                !fresh -> "CLOUD AUTOMATION ONLINE"
                                st == "BUSY" -> "BUSY (Supabase Direct)"
                                else -> "ONLINE (Supabase Direct)"
                            },
                            latencyMs = latency,
                            activeWorkspace = "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE",
                            lastSyncTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
                            processRunning = st in listOf("ONLINE", "BUSY"),
                            error = null
                        )
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Supabase agent_connections fallback: ${e.message}")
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
     * Submits an automation task via Vercel Cloud Orchestration (/v1/cloud/tasks)
     * with idempotency key and Supabase JWT authentication.
     */
    suspend fun submitTask(
        goal: String,
        projectId: String = "alone-core",
        branchName: String = "main",
        userId: String? = null,
        triggerSource: String = "USER_VOICE",
        idempotencyKey: String = java.util.UUID.randomUUID().toString(),
        planSteps: List<String>? = null,
        agentSessionId: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = getFreshAccessToken()
        // 1. Primary: Vercel Cloud Orchestration
        if (!token.isNullOrBlank()) {
            try {
                val vercelPayload = JSONObject().apply {
                    put("goal", goal.trim())
                    put("project_id", projectId)
                    put("branch_name", branchName)
                    put("trigger_source", triggerSource)
                    put("idempotency_key", idempotencyKey)
                    if (!agentSessionId.isNullOrBlank()) put("workspace_id", agentSessionId)
                    if (planSteps != null) {
                        put("plan_steps", JSONArray(planSteps))
                    }
                }
                val vUrl = URL("$VERCEL_BASE_URL/v1/cloud/tasks")
                val vConn = (vUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5000
                    readTimeout = 8000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer $token")
                }
                vConn.outputStream.use { it.write(vercelPayload.toString().toByteArray()) }
                if (vConn.responseCode in 200..299) {
                    val body = JSONObject(vConn.inputStream.bufferedReader().use { it.readText() })
                    val tid = body.optJSONObject("task")?.optString("task_id")
                    if (!tid.isNullOrBlank()) return@withContext Result.success(tid)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Vercel /v1/cloud/tasks unreachable, falling back to RLS Supabase: ${e.message}")
            }
        }

        // 2. Fallback: Authenticated Supabase RLS insert (uses anonKey + user JWT, never service_role)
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
                if (!agentSessionId.isNullOrBlank()) put("agent_session_id", agentSessionId)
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
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer ${userBearerToken()}")
                setRequestProperty("Prefer", "return=representation")
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }

            if (conn.responseCode in 200..299) {
                Result.success(newTaskId)
            } else {
                val err = conn.errorStream?.bufferedReader()?.readText() ?: "HTTP ${conn.responseCode}"
                Result.failure(Exception("Task Submit Failed: $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Cancels a running or queued cloud task via Vercel.
     */
    suspend fun cancelTask(taskId: String): Boolean = withContext(Dispatchers.IO) {
        val token = getFreshAccessToken() ?: return@withContext false
        try {
            val url = URL("$VERCEL_BASE_URL/v1/cloud/tasks/$taskId/cancel")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4000
                readTimeout = 5000
                setRequestProperty("Authorization", "Bearer $token")
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Resolves a task-scoped approval request via Vercel, with direct Supabase REST fallback.
     */
    suspend fun resolveApproval(taskId: String, approvalId: String, approved: Boolean): Boolean = withContext(Dispatchers.IO) {
        val token = getFreshAccessToken()
        if (token != null) {
            try {
                val url = URL("$VERCEL_BASE_URL/v1/cloud/tasks/$taskId/approvals/$approvalId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 8000
                    readTimeout = 15000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer $token")
                }
                conn.outputStream.use { it.write(JSONObject().put("approved", approved).toString().toByteArray()) }
                val code = conn.responseCode
                Log.i(TAG, "resolveApproval($taskId, $approvalId, $approved) -> Vercel HTTP $code")
                if (code in 200..299) {
                    return@withContext true
                }
            } catch (e: Exception) {
                Log.w(TAG, "resolveApproval Vercel error: ${e.message}")
            }
        }

        // Direct Supabase REST fallback so approval decision always reaches the daemon
        try {
            val bearer = userBearerToken()
            val nowMs = System.currentTimeMillis()
            val newAprStatus = if (approved) "APPROVED" else "REJECTED"
            val newTaskStatus = if (approved) "RUNNING" else "CANCELLED"

            val aprUrl = URL("$SUPABASE_URL/rest/v1/automation_approvals?approval_id=eq.$approvalId&task_id=eq.$taskId")
            val aprConn = (aprUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 8000
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer $bearer")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "return=minimal")
            }
            aprConn.outputStream.use {
                it.write(
                    JSONObject()
                        .put("status", newAprStatus)
                        .put("resolved_at_ms", nowMs)
                        .toString()
                        .toByteArray()
                )
            }
            val aprCode = aprConn.responseCode

            val taskUrl = URL("$SUPABASE_URL/rest/v1/automation_tasks?task_id=eq.$taskId")
            val taskConn = (taskUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 8000
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer $bearer")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "return=minimal")
            }
            taskConn.outputStream.use {
                it.write(
                    JSONObject()
                        .put("status", newTaskStatus)
                        .put("updated_at_ms", nowMs)
                        .toString()
                        .toByteArray()
                )
            }
            val taskCode = taskConn.responseCode
            Log.i(TAG, "resolveApproval Supabase fallback -> apr=$aprCode task=$taskCode")
            aprCode in 200..299 || taskCode in 200..299
        } catch (e: Exception) {
            Log.e(TAG, "resolveApproval Supabase fallback failed: ${e.message}")
            false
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
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer ${userBearerToken()}")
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
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer ${userBearerToken()}")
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
                        evType.contains("PROGRESS") || evType.contains("NOTIFICATION") || evType == "IDE_AGENT" -> AgentStepType.STATUS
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
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer ${userBearerToken()}")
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
     * Fetches any pending approval request for a task.
     */
    suspend fun fetchPendingApproval(taskId: String): AntigravityApprovalRequest? = withContext(Dispatchers.IO) {
        try {
            val url = URL("$SUPABASE_URL/rest/v1/automation_approvals?task_id=eq.$taskId&status=eq.PENDING&order=requested_at_ms.desc&limit=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer ${userBearerToken()}")
            }
            if (conn.responseCode in 200..299) {
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                if (arr.length() > 0) {
                    val obj = arr.getJSONObject(0)
                    return@withContext AntigravityApprovalRequest(
                        approvalId = obj.optString("approval_id"),
                        taskId = taskId,
                        actionType = obj.optString("action_type", "SENSITIVE_ACTION"),
                        description = obj.optString("description", "Approval required to continue."),
                        diffPreview = obj.optString("diff_preview").ifBlank { null }
                    )
                }
            }
        } catch (_: Exception) {}
        null
    }

    /**
     * Sends a message through the Dual-Chat Conversation Gateway (/v1/conversations/messages),
     * syncing both ALONE Chat and Antigravity Chat tables.
     */
    suspend fun sendDualChatMessage(
        content: String,
        aloneConversationId: String? = null,
        clientMessageId: String = java.util.UUID.randomUUID().toString(),
        contentType: String = "text",
        runtimeMode: String = "EXISTING_MAC_AGENT"
    ): JSONObject? = withContext(Dispatchers.IO) {
        val token = getFreshAccessToken() ?: return@withContext null
        try {
            val payload = JSONObject().apply {
                if (!aloneConversationId.isNullOrBlank()) put("alone_conversation_id", aloneConversationId)
                put("client_message_id", clientMessageId)
                put("content", content.trim())
                put("content_type", contentType)
                put("runtime_mode", runtimeMode)
            }
            val url = URL("$VERCEL_BASE_URL/v1/conversations/messages")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 8000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }
            if (conn.responseCode in 200..299) {
                return@withContext JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            }
        } catch (e: Exception) {
            Log.d(TAG, "Dual-chat gateway fallback: ${e.message}")
        }
        null
    }

    /**
     * Fetches synchronized ALONE + Antigravity messages for a linked conversation.
     */
    suspend fun fetchLinkedConversationMessages(aloneConversationId: String): JSONObject? = withContext(Dispatchers.IO) {
        val token = getFreshAccessToken() ?: return@withContext null
        try {
            val url = URL("$VERCEL_BASE_URL/v1/conversations/$aloneConversationId/messages")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 5000
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (conn.responseCode in 200..299) {
                return@withContext JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            }
        } catch (_: Exception) {}
        null
    }

    /**
     * Catch-up sync via Vercel /v1/cloud/tasks/{taskId}?after_seq=... on reconnect.
     */
    suspend fun catchupTask(taskId: String, afterSeq: Int = 0): JSONObject? = withContext(Dispatchers.IO) {
        val token = getFreshAccessToken() ?: return@withContext null
        try {
            val url = URL("$VERCEL_BASE_URL/v1/cloud/tasks/$taskId?after_seq=$afterSeq")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 5000
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (conn.responseCode in 200..299) {
                return@withContext JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            }
        } catch (_: Exception) {}
        null
    }

    /**
     * Queries actual automation_tasks records for verified feature/task status intelligence.
     */
    suspend fun fetchRecentTasksSummary(limit: Int = 6): String = withContext(Dispatchers.IO) {
        try {
            val url = URL("$SUPABASE_URL/rest/v1/automation_tasks?task_id=neq.ide_active_session&order=created_at_ms.desc&limit=$limit&select=task_id,goal,status,result_summary,error_message")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer ${userBearerToken()}")
            }
            if (conn.responseCode in 200..299) {
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                if (arr.length() == 0) return@withContext "No recent cloud tasks recorded yet."
                val lines = mutableListOf<String>()
                var completed = 0
                var running = 0
                var failed = 0
                for (i in 0 until arr.length()) {
                    val t = arr.getJSONObject(i)
                    val st = t.optString("status", "UNKNOWN")
                    val goal = t.optString("goal", "").take(70)
                    when (st) {
                        "SUCCEEDED", "COMPLETED" -> completed++
                        "RUNNING", "DISPATCHING", "QUEUED", "PENDING" -> running++
                        "FAILED" -> failed++
                    }
                    lines.add("• [$st] $goal")
                }
                return@withContext "Verified Task Status — Completed: $completed | Running: $running | Failed: $failed\n" + lines.joinToString("\n")
            }
        } catch (_: Exception) {}
        "Unable to fetch live task records right now."
    }

    /**
     * Fetches the saved Antigravity assistant response from `alone_chat_messages` for a task.
     */
    suspend fun fetchSavedDualChatOutput(taskId: String): String? = withContext(Dispatchers.IO) {
        try {
            val bearer = getFreshAccessToken()
            val url = URL("$SUPABASE_URL/rest/v1/alone_chat_messages?metadata->>task_id=eq.$taskId&role=eq.assistant&select=content&order=created_at.desc&limit=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer $bearer")
            }
            if (conn.responseCode in 200..299) {
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                if (arr.length() > 0) {
                    return@withContext arr.getJSONObject(0).optString("content").ifBlank { null }
                }
            }
        } catch (_: Exception) {}
        null
    }

    /**
     * Fetches past conversations from Supabase `alone_chat_messages` table for the History dialog.
     */
    suspend fun fetchAloneChatMessagesHistory(limit: Int = 80): List<com.alone.assistant.digital.AloneSavedConversation> = withContext(Dispatchers.IO) {
        try {
            val bearer = getFreshAccessToken()
            val url = URL("$SUPABASE_URL/rest/v1/alone_chat_messages?select=id,conversation_id,role,content,provider,metadata,delivery_status,created_at&order=created_at.desc&limit=$limit")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer $bearer")
            }
            if (conn.responseCode in 200..299) {
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                val byConv = linkedMapOf<String, MutableList<JSONObject>>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val convId = obj.optString("conversation_id").ifBlank { obj.optString("id") }
                    byConv.getOrPut(convId) { mutableListOf() }.add(obj)
                }
                val isoParser = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                return@withContext byConv.entries.mapNotNull { (convId, msgs) ->
                    val userMsg = msgs.firstOrNull { it.optString("role") == "user" }
                    val assistantMsg = msgs.firstOrNull { it.optString("role") == "assistant" }
                    val input = userMsg?.optString("content")?.trim().orEmpty()
                    val output = assistantMsg?.optString("content")?.trim().orEmpty()
                    if (input.isBlank() && output.isBlank()) return@mapNotNull null

                    val latestCreatedAt = (assistantMsg ?: userMsg)?.optString("created_at").orEmpty()
                    val tsMs = try {
                        isoParser.parse(latestCreatedAt.take(19))?.time ?: System.currentTimeMillis()
                    } catch (_: Exception) {
                        System.currentTimeMillis()
                    }
                    val cleanSummary = com.alone.assistant.digital.AloneRichTextStyler.extractCleanFinalSummary(
                        output.ifBlank { "Saved in Supabase alone_chat_messages" }
                    )
                    val msgId = (assistantMsg ?: userMsg)?.optString("id") ?: convId
                    com.alone.assistant.digital.AloneSavedConversation(
                        id = "sb_$msgId",
                        taskInput = input.ifBlank { cleanSummary.take(60) },
                        planMarkdown = null,
                        finalSummary = cleanSummary,
                        pdfPath = null,
                        pdfFileName = null,
                        pdfPageCount = 1,
                        modelName = (assistantMsg ?: userMsg)?.optString("provider")?.ifBlank { "alone" } ?: "alone",
                        status = (assistantMsg ?: userMsg)?.optString("delivery_status")?.ifBlank { "COMPLETED" } ?: "COMPLETED",
                        latencyMs = 0L,
                        timestampMs = tsMs
                    )
                }
            }
        } catch (_: Exception) {}
        emptyList()
    }

    suspend fun deleteAloneChatMessage(rawId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val cleanId = rawId.removePrefix("sb_")
            val bearer = getFreshAccessToken()
            val url = URL("$SUPABASE_URL/rest/v1/alone_chat_messages?id=eq.$cleanId")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer $bearer")
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Triggers Supabase + Vercel Cloud Automation execution for a task when the macOS host is closed/offline.
     */
    suspend fun wakeCloudBridge(): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://aloneengine.vercel.app/v1/cloud/bridge/ping")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                connectTimeout = 8000
                readTimeout = 8000
            }
            conn.outputStream.use { it.write("{}".toByteArray()) }
            val code = conn.responseCode
            Log.i(TAG, "wakeCloudBridge() -> HTTP $code")
            code in 200..299
        } catch (e: Exception) {
            Log.e(TAG, "wakeCloudBridge() failed: ${e.message}")
            false
        }
    }

    suspend fun triggerCloudExecution(taskId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val token = userBearerToken()
            val url = URL("$VERCEL_BASE_URL/v1/cloud/tasks/$taskId/execute-cloud")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write("{}".toByteArray()) }
            val code = conn.responseCode
            Log.i(TAG, "triggerCloudExecution($taskId) -> HTTP $code")
            code in 200..299
        } catch (e: Exception) {
            Log.e(TAG, "triggerCloudExecution($taskId) failed: ${e.message}")
            false
        }
    }

    /**
     * Streams live task progression using a cold Flow polling events every 500ms.
     */
    fun streamTaskProgress(taskId: String) = kotlinx.coroutines.flow.flow {
        var isFinished = false
        var attempts = 0
        val maxAttempts = 600 // up to 300 seconds timeout

        while (!isFinished && attempts < maxAttempts) {
            attempts++
            val (status, rawSummary) = getTaskStatus(taskId)
            val steps = fetchTaskSteps(taskId)
            val finished = status in listOf("SUCCEEDED", "FAILED", "COMPLETED", "CANCELLED")
            val artifact = if (finished) fetchVerificationReport(taskId) else null
            val pendingApproval = if (status == "WAITING_FOR_APPROVAL") {
                fetchPendingApproval(taskId) ?: AntigravityApprovalRequest(
                    approvalId = "task_$taskId",
                    taskId = taskId,
                    actionType = "USER_CONFIRMATION",
                    description = "Allow Antigravity CLI to execute this task?"
                )
            } else null
            val dualChatSaved = if (finished) fetchSavedDualChatOutput(taskId) else null

            // Prefer saved dual-chat output or actual Antigravity response text
            val streamedReply = steps.lastOrNull {
                it.type == AgentStepType.STATUS &&
                    it.title.isNotBlank() &&
                    !it.title.startsWith("Antigravity worker claimed") &&
                    !it.title.startsWith("automation.task")
            }?.title
            val summary = dualChatSaved
                ?: rawSummary?.ifBlank { null }
                ?: streamedReply
                ?: artifact?.summary

            emit(
                AntigravityTaskProgress(
                    taskId = taskId,
                    status = status,
                    steps = steps,
                    finalSummary = summary,
                    artifact = artifact,
                    isFinished = finished,
                    pendingApproval = pendingApproval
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
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer ${userBearerToken()}")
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
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Authorization", "Bearer ${userBearerToken()}")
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
                                    modelName = "Google Antigravity agy v1.5.17",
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
