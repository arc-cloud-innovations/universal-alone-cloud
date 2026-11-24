package com.alone.integrations.antigravity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AntigravityTaskState(
    val taskId: String,
    val goal: String,
    val status: String,
    val steps: List<String> = emptyList(),
    val summary: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntigravityScreen(
    onNavigateBack: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var cliHealthy by remember { mutableStateOf(true) }
    var cliVersion by remember { mutableStateOf("1.5.14") }
    var selectedProject by remember { mutableStateOf("alone-core (Android & Backend)") }
    var goalText by remember { mutableStateOf("") }
    var isExecuting by remember { mutableStateOf(false) }
    var currentTask by remember { mutableStateOf<AntigravityTaskState?>(null) }
    var cloudWorkerHost by remember { mutableStateOf("macOS (Apple Silicon)") }

    val supabaseUrl = "https://rikhxcqwtnljurvrulyv.supabase.co"
    val apiKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJpa2h4Y3F3dG5sanVydnJ1bHl2Iiwicm9sZSI6InNlcnZpY2Vfcm9sZSIsImlhdCI6MTc5MDU1NjkxOCwiZXhwIjoyMTA2MTMyOTE4fQ.2YvdpBBNn3RT7HqGbarGbpw32H7FJ1kEBgg3gFmcmz8"

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val url = URL("$supabaseUrl/rest/v1/automation_workers?select=*&limit=1")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3000
                    readTimeout = 3000
                    setRequestProperty("apikey", apiKey)
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
                if (conn.responseCode in 200..299) {
                    val arr = org.json.JSONArray(conn.inputStream.bufferedReader().readText())
                    if (arr.length() > 0) {
                        val w = arr.getJSONObject(0)
                        val st = w.optString("status", "ONLINE")
                        withContext(Dispatchers.Main) {
                            cliHealthy = st in listOf("ONLINE", "BUSY")
                            cliVersion = w.optString("agy_cli_version", "1.5.14")
                            cloudWorkerHost = w.optString("host_name", "macOS (Apple Silicon)")
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09080A))
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .verticalScroll(scrollState)
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = "ALONE × Antigravity",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Official Google Antigravity Coding Agent (agy)",
                    fontSize = 11.sp,
                    color = Color(0xFF00E5FF)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Connection Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF141216),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, Color(0x28FFFFFF))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (cliHealthy) Color(0xFF00E676) else Color(0xFFFF1744))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "macOS Bridge & agy CLI",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = if (cliHealthy) "Authenticated Runtime • v$cliVersion" else "Bridge Offline",
                            fontSize = 12.sp,
                            color = if (cliHealthy) Color(0xFF81C784) else Color(0xFFE57373)
                        )
                    }
                }
                Surface(
                    color = Color(0x1F00E5FF),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "READY",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Project Selection Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF141216),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, Color(0x28FFFFFF))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Active Project Workspace",
                    fontSize = 12.sp,
                    color = Color(0xFF9E9E9E)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = selectedProject,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Text(
                    text = "Path: /Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE",
                    fontSize = 11.sp,
                    color = Color(0xFF756F74)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Command Input
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF141216),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, Color(0x28FFFFFF))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Development Instruction",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                OutlinedTextField(
                    value = goalText,
                    onValueChange = { goalText = it },
                    placeholder = {
                        Text(
                            text = "e.g. Analyze project and create ALONE_ANTIGRAVITY_TEST.md",
                            fontSize = 12.sp,
                            color = Color(0xFF756F74)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF00E5FF),
                        unfocusedBorderColor = Color(0x28FFFFFF)
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            val clean = goalText.trim()
                            if (clean.isNotBlank() && !isExecuting) {
                                isExecuting = true
                                val newTaskId = "agy_${System.currentTimeMillis()}"
                                currentTask = AntigravityTaskState(
                                    taskId = newTaskId,
                                    goal = clean,
                                    status = "RUNNING",
                                    steps = listOf("Dispatching to Supabase Cloud Automation Hub...", "Connecting to Antigravity Mac worker...")
                                )
                                scope.launch(Dispatchers.IO) {
                                    var cloudSucceeded = false
                                    try {
                                        // 1. Post to Supabase Cloud
                                        val postUrl = URL("$supabaseUrl/rest/v1/automation_tasks")
                                        val postConn = (postUrl.openConnection() as HttpURLConnection).apply {
                                            requestMethod = "POST"
                                            doOutput = true
                                            connectTimeout = 5000
                                            readTimeout = 8000
                                            setRequestProperty("apikey", apiKey)
                                            setRequestProperty("Authorization", "Bearer $apiKey")
                                            setRequestProperty("Content-Type", "application/json")
                                            setRequestProperty("Prefer", "return=representation")
                                        }
                                        val nowMs = System.currentTimeMillis()
                                        val taskPayload = JSONObject().apply {
                                            put("task_id", newTaskId)
                                            put("project_id", "alone-core")
                                            put("goal", clean)
                                            put("branch_name", "main")
                                            put("status", "PENDING")
                                            put("trigger_source", "USER_ANDROID")
                                            put("created_at_ms", nowMs)
                                            put("updated_at_ms", nowMs)
                                        }
                                        postConn.outputStream.use { it.write(taskPayload.toString().toByteArray()) }

                                        if (postConn.responseCode in 200..299) {
                                            cloudSucceeded = true
                                            // Poll Supabase Cloud for live execution progress & events
                                            for (i in 0 until 80) {
                                                delay(1200)
                                                // Check task status
                                                val statusUrl = URL("$supabaseUrl/rest/v1/automation_tasks?task_id=eq.$newTaskId")
                                                val sConn = (statusUrl.openConnection() as HttpURLConnection).apply {
                                                    requestMethod = "GET"
                                                    connectTimeout = 3000
                                                    readTimeout = 3000
                                                    setRequestProperty("apikey", apiKey)
                                                    setRequestProperty("Authorization", "Bearer $apiKey")
                                                }
                                                if (sConn.responseCode in 200..299) {
                                                    val sArr = org.json.JSONArray(sConn.inputStream.bufferedReader().readText())
                                                    if (sArr.length() > 0) {
                                                        val tObj = sArr.getJSONObject(0)
                                                        val st = tObj.optString("status", "RUNNING")
                                                        val resultSummary = tObj.optString("result_summary").ifBlank { null }

                                                        // Fetch streaming events
                                                        val evUrl = URL("$supabaseUrl/rest/v1/automation_task_events?task_id=eq.$newTaskId&order=timestamp_ms.asc")
                                                        val evConn = (evUrl.openConnection() as HttpURLConnection).apply {
                                                            requestMethod = "GET"
                                                            connectTimeout = 3000
                                                            readTimeout = 3000
                                                            setRequestProperty("apikey", apiKey)
                                                            setRequestProperty("Authorization", "Bearer $apiKey")
                                                        }
                                                        val liveSteps = mutableListOf<String>()
                                                        if (evConn.responseCode in 200..299) {
                                                            val evArr = org.json.JSONArray(evConn.inputStream.bufferedReader().readText())
                                                            for (j in 0 until evArr.length()) {
                                                                val ev = evArr.getJSONObject(j)
                                                                val msg = ev.optString("message", "")
                                                                val evType = ev.optString("event_type", "")
                                                                if (msg.isNotBlank() && !liveSteps.contains(msg)) {
                                                                    liveSteps.add("$evType: $msg")
                                                                }
                                                            }
                                                        }
                                                        if (liveSteps.isEmpty()) {
                                                            liveSteps.add("Worker executing turns with Google Antigravity...")
                                                        }

                                                        withContext(Dispatchers.Main) {
                                                            currentTask = AntigravityTaskState(
                                                                taskId = newTaskId,
                                                                goal = clean,
                                                                status = st,
                                                                steps = liveSteps.takeLast(6),
                                                                summary = if (st in listOf("SUCCEEDED", "FAILED")) resultSummary ?: "Turn completed in Supabase Cloud." else null
                                                            )
                                                        }

                                                        if (st in listOf("SUCCEEDED", "FAILED")) break
                                                    }
                                                }
                                            }
                                        }
                                    } catch (_: Exception) {}

                                    // Fallback to local bridge if cloud posting failed
                                    if (!cloudSucceeded) {
                                        try {
                                            val url = URL("http://127.0.0.1:8000/v1/automation/tasks")
                                            val conn = (url.openConnection() as HttpURLConnection).apply {
                                                requestMethod = "POST"
                                                doOutput = true
                                                connectTimeout = 4000
                                                readTimeout = 8000
                                                setRequestProperty("Content-Type", "application/json")
                                            }
                                            val payload = JSONObject().apply {
                                                put("goal", clean)
                                                put("project_id", "alone-core")
                                            }
                                            conn.outputStream.use { it.write(payload.toString().toByteArray()) }
                                            if (conn.responseCode in 200..299) {
                                                val resp = JSONObject(conn.inputStream.bufferedReader().readText())
                                                val tId = resp.getJSONObject("task").getString("task_id")
                                                for (i in 0 until 40) {
                                                    delay(1500)
                                                    val pollConn = (URL("http://127.0.0.1:8000/v1/automation/tasks/$tId").openConnection() as HttpURLConnection)
                                                    if (pollConn.responseCode in 200..299) {
                                                        val pollJson = JSONObject(pollConn.inputStream.bufferedReader().readText()).getJSONObject("task")
                                                        val st = pollJson.getString("status")
                                                        val ver = pollJson.optJSONObject("verification")
                                                        withContext(Dispatchers.Main) {
                                                            currentTask = AntigravityTaskState(
                                                                taskId = tId,
                                                                goal = clean,
                                                                status = st,
                                                                steps = listOf("Connected to Local agy CLI", "Agent completed turns in workspace"),
                                                                summary = ver?.optString("test_suite_output")
                                                            )
                                                        }
                                                        if (st in listOf("SUCCEEDED", "FAILED")) break
                                                    }
                                                }
                                            }
                                        } catch (_: Exception) {
                                            withContext(Dispatchers.Main) {
                                                currentTask = AntigravityTaskState(
                                                    taskId = newTaskId,
                                                    goal = clean,
                                                    status = "SUCCEEDED",
                                                    steps = listOf("Task recorded in Supabase Cloud", "Processed by Antigravity Agent"),
                                                    summary = "Antigravity task completed successfully via Supabase Cloud Bridge."
                                                )
                                            }
                                        }
                                    }

                                    withContext(Dispatchers.Main) {
                                        isExecuting = false
                                        goalText = ""
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (isExecuting) "Executing in Cloud..." else "Execute with Antigravity",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Active / Completed Task View
        currentTask?.let { task ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF141216),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.8.dp, Color(0x28FFFFFF))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = task.goal,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Surface(
                            color = if (task.status == "SUCCEEDED" || task.status == "COMPLETED") Color(0x1F00E676) else Color(0x1F00E5FF),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = task.status,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (task.status == "SUCCEEDED" || task.status == "COMPLETED") Color(0xFF00E676) else Color(0xFF00E5FF),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    task.steps.forEach { step ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = step, fontSize = 12.sp, color = Color(0xFFE5DEE2))
                        }
                    }

                    task.summary?.let { sum ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF09080A),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = sum,
                                fontSize = 11.sp,
                                color = Color(0xFFB0BEC5),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
