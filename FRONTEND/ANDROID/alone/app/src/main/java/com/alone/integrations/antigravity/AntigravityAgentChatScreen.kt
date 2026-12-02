package com.alone.integrations.antigravity

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.cloud.*
import com.alone.ui.theme.AloneFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntigravityAgentChatScreen(
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cloudClient = remember { AntigravityCloudClient.getInstance(context) }
    val workerState by cloudClient.connectionState.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var selectedArtifactForModal by remember { mutableStateOf<AntigravityArtifact?>(null) }

    // Seed conversation with initial welcoming agent turn
    val turns = remember {
        mutableStateListOf(
            AntigravityAgentTurn(
                id = "init_welcome",
                role = "assistant",
                inputPrompt = "",
                outputSummary = "Google Antigravity Cloud Bridge (agy v1.5.14) is connected. Running in native headless stream-json mode on your macOS host.\n\nReady for autonomous agent tasks, git diff inspections, codebase refactoring, and multi-turn verification.",
                status = AntigravityTurnStatus.COMPLETED,
                modelBadge = "Google Antigravity agy v1.5.14",
                latencyMs = workerState.latencyMs
            )
        )
    }

    val listState = rememberLazyListState()

    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.size - 1)
        }
    }

    // Function to dispatch a new task to Antigravity Cloud Bridge
    val dispatchTask: (String) -> Unit = { rawPrompt ->
        val goal = rawPrompt.trim()
        if (goal.isNotBlank()) {
            inputText = ""
            val userTurnId = "user_${System.currentTimeMillis()}"
            val assistantTurnId = "agent_${System.currentTimeMillis()}"

            // 1. Add User Input Turn
            turns.add(
                AntigravityAgentTurn(
                    id = userTurnId,
                    role = "user",
                    inputPrompt = goal,
                    status = AntigravityTurnStatus.COMPLETED
                )
            )

            // 2. Add Streaming Assistant Turn
            val initialAssistantTurn = AntigravityAgentTurn(
                id = assistantTurnId,
                role = "assistant",
                inputPrompt = goal,
                outputSummary = "Dispatching goal to Google Antigravity on macOS host...",
                status = AntigravityTurnStatus.STREAMING,
                modelBadge = "Google Antigravity agy v1.5.14"
            )
            turns.add(initialAssistantTurn)

            // 3. Launch execution & live streaming
            scope.launch(Dispatchers.IO) {
                val startMs = System.currentTimeMillis()
                val submitResult = cloudClient.submitTask(
                    goal = goal,
                    triggerSource = "AGENT_CHAT_UI"
                )

                if (submitResult.isSuccess) {
                    val taskId = submitResult.getOrThrow()
                    withContext(Dispatchers.Main) {
                        val idx = turns.indexOfFirst { it.id == assistantTurnId }
                        if (idx >= 0) {
                            turns[idx] = turns[idx].copy(
                                taskId = taskId,
                                outputSummary = "Task claimed. Antigravity worker executing on macOS host...",
                                steps = listOf(
                                    AntigravityAgentStep(
                                        title = "Antigravity worker claimed task on macOS host",
                                        type = AgentStepType.STATUS,
                                        detail = "Workspace: /Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE"
                                    )
                                )
                            )
                        }
                    }

                    // Collect live progress from Supabase Cloud Bridge
                    cloudClient.streamTaskProgress(taskId).collectLatest { progress ->
                        withContext(Dispatchers.Main) {
                            val idx = turns.indexOfFirst { it.id == assistantTurnId }
                            if (idx >= 0) {
                                val currentTurn = turns[idx]
                                val finalSummary = progress.finalSummary?.ifBlank { null }
                                    ?: if (progress.isFinished) "Antigravity task completed successfully." else currentTurn.outputSummary

                                val turnStatus = when {
                                    !progress.isFinished -> AntigravityTurnStatus.STREAMING
                                    progress.status == "FAILED" -> AntigravityTurnStatus.FAILED
                                    else -> AntigravityTurnStatus.COMPLETED
                                }

                                turns[idx] = currentTurn.copy(
                                    steps = progress.steps.ifEmpty { currentTurn.steps },
                                    outputSummary = finalSummary,
                                    artifact = progress.artifact ?: currentTurn.artifact,
                                    status = turnStatus,
                                    latencyMs = System.currentTimeMillis() - startMs
                                )
                            }
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        val idx = turns.indexOfFirst { it.id == assistantTurnId }
                        if (idx >= 0) {
                            turns[idx] = turns[idx].copy(
                                outputSummary = "Failed to submit task to Antigravity Cloud Bridge: ${submitResult.exceptionOrNull()?.localizedMessage}",
                                status = AntigravityTurnStatus.FAILED
                            )
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            Surface(
                color = Color(0xFF0D1117),
                border = BorderStroke(0.8.dp, Color(0xFF30363D))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color(0xFFC9D1D9)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Antigravity Cloud Agent",
                                fontFamily = AloneFonts.MainHeading,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color(0xFFF0F6FC)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = Color(0x2800E5FF),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.6.dp, Color(0x6600E5FF))
                            ) {
                                Text(
                                    text = "alone-core",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = Color(0xFF00E5FF),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (workerState.isOnline) Color(0xFF3FB950) else Color(0xFFF85149))
                            )
                            Text(
                                text = if (workerState.isOnline) "ONLINE · ${workerState.latencyMs}ms · agy v${workerState.cliVersion}" else "OFFLINE",
                                fontFamily = AloneFonts.Subtext,
                                fontSize = 11.sp,
                                color = if (workerState.isOnline) Color(0xFF8B949E) else Color(0xFFF85149)
                            )
                        }
                    }

                    IconButton(onClick = { cloudClient.refreshStatusInBackground() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = Color(0xFF8B949E)
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = Color(0xFF0D1117),
                border = BorderStroke(0.8.dp, Color(0xFF30363D))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // Quick Action Capsules
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            QuickActionChip(
                                label = "Inspect git status",
                                icon = Icons.Default.Code,
                                onClick = { dispatchTask("inspect git status and verify workspace diffs") }
                            )
                        }
                        item {
                            QuickActionChip(
                                label = "Verify build integrity",
                                icon = Icons.Default.CheckCircle,
                                onClick = { dispatchTask("verify build integrity and assemble release APK") }
                            )
                        }
                        item {
                            QuickActionChip(
                                label = "Check bridge latency",
                                icon = Icons.Default.Speed,
                                onClick = { dispatchTask("check Antigravity Cloud Bridge latency and worker health") }
                            )
                        }
                        item {
                            QuickActionChip(
                                label = "Active workspace",
                                icon = Icons.Default.Folder,
                                onClick = { dispatchTask("show active workspace path and git branch") }
                            )
                        }
                    }

                    // Input Field & Send Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = {
                                Text(
                                    text = "Send task or prompt to Antigravity Agent...",
                                    fontFamily = AloneFonts.Subtext,
                                    fontSize = 13.sp,
                                    color = Color(0xFF8B949E)
                                )
                            },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = AloneFonts.Subtext,
                                fontSize = 14.sp,
                                color = Color(0xFFF0F6FC)
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { dispatchTask(inputText) }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color(0xFFF0F6FC),
                                unfocusedTextColor = Color(0xFFF0F6FC),
                                focusedBorderColor = Color(0xFF58A6FF),
                                unfocusedBorderColor = Color(0xFF30363D),
                                focusedContainerColor = Color(0xFF161B22),
                                unfocusedContainerColor = Color(0xFF161B22)
                            )
                        )

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (inputText.isNotBlank()) Color(0xFF238636) else Color(0xFF21262D))
                                .clickable(enabled = inputText.isNotBlank()) {
                                    dispatchTask(inputText)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = if (inputText.isNotBlank()) Color.White else Color(0xFF8B949E),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF09080A))
                .padding(paddingValues)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(turns, key = { it.id }) { turn ->
                    if (turn.role == "user") {
                        UserInputBubble(turn = turn)
                    } else {
                        AntigravityAgentOutputCard(
                            turn = turn,
                            onReviewArtifact = { artifact ->
                                selectedArtifactForModal = artifact
                            }
                        )
                    }
                }
            }

            // Modal dialog for reviewing artifact / verification reports
            selectedArtifactForModal?.let { artifact ->
                ArtifactReviewDialog(
                    artifact = artifact,
                    onDismiss = { selectedArtifactForModal = null }
                )
            }
        }
    }
}

/**
 * User Input Message Bubble
 */
@Composable
private fun UserInputBubble(turn: AntigravityAgentTurn) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF1F242C),
            border = BorderStroke(0.8.dp, Color(0xFF38444D))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "You",
                        fontFamily = AloneFonts.Subtext,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = Color(0xFF58A6FF)
                    )
                    Text(
                        text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(turn.timestampMs)),
                        fontFamily = AloneFonts.Subtext,
                        fontSize = 10.sp,
                        color = Color(0xFF8B949E)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = turn.inputPrompt,
                    fontFamily = AloneFonts.Subtext,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = Color(0xFFF0F6FC)
                )
            }
        }
    }
}

/**
 * Antigravity Agent Output Card (Matching Reference Screen)
 */
@Composable
private fun AntigravityAgentOutputCard(
    turn: AntigravityAgentTurn,
    onReviewArtifact: (AntigravityArtifact) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF161B22),
        border = BorderStroke(1.dp, Color(0xFF30363D))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Badge + Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = Color(0x22238636),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.8.dp, Color(0xFF3FB950))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3FB950))
                        )
                        Text(
                            text = turn.modelBadge,
                            fontFamily = AloneFonts.Subtext,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = Color(0xFF3FB950)
                        )
                    }
                }

                val statusText = when (turn.status) {
                    AntigravityTurnStatus.STREAMING -> "EXECUTING..."
                    AntigravityTurnStatus.FAILED -> "FAILED"
                    else -> if (turn.latencyMs > 0) "${turn.latencyMs}ms" else "COMPLETED"
                }
                val statusColor = when (turn.status) {
                    AntigravityTurnStatus.STREAMING -> Color(0xFF58A6FF)
                    AntigravityTurnStatus.FAILED -> Color(0xFFF85149)
                    else -> Color(0xFF8B949E)
                }

                Text(
                    text = statusText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = statusColor
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1. Thinking & Execution Steps Accordion
            if (turn.steps.isNotEmpty()) {
                var isExpanded by remember { mutableStateOf(turn.status == AntigravityTurnStatus.STREAMING) }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(0.8.dp, Color(0xFF21262D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isExpanded = !isExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Expand",
                                    tint = Color(0xFF58A6FF),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Agent Execution Steps (${turn.steps.size})",
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFFC9D1D9)
                                )
                            }

                            if (turn.status == AntigravityTurnStatus.STREAMING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF58A6FF)
                                )
                            }
                        }

                        if (isExpanded) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                turn.steps.forEach { step ->
                                    AgentStepRow(step = step)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

            // 2. Main Markdown Output / Synthesis Text
            if (turn.outputSummary.isNotBlank()) {
                Text(
                    text = turn.outputSummary,
                    fontFamily = AloneFonts.MainHeading,
                    fontStyle = FontStyle.Italic,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = Color(0xFFE6EDF3)
                )
            }

            // 3. Artifact / Diff Capsule (Matching Reference Screen `10 files changed +217 -108`)
            turn.artifact?.let { artifact ->
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(0.8.dp, Color(0xFF30363D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "Artifact",
                                tint = Color(0xFF58A6FF),
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = artifact.title,
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFFF0F6FC)
                                )
                                if (artifact.linesAdded > 0 || artifact.linesRemoved > 0) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "+${artifact.linesAdded}",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            color = Color(0xFF3FB950)
                                        )
                                        Text(
                                            text = "-${artifact.linesRemoved}",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            color = Color(0xFFF85149)
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = { onReviewArtifact(artifact) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF21262D)),
                            border = BorderStroke(0.8.dp, Color(0xFF30363D)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Review",
                                fontFamily = AloneFonts.Subtext,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color(0xFF58A6FF)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single Agent Step Row inside Accordion
 */
@Composable
private fun AgentStepRow(step: AntigravityAgentStep) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF161B22), RoundedCornerShape(6.dp))
            .padding(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val icon = when (step.type) {
                AgentStepType.COMMAND_RUN -> Icons.Default.Terminal
                AgentStepType.TOOL_CALL   -> Icons.Default.Build
                AgentStepType.DIFF_UPDATE -> Icons.Default.Difference
                AgentStepType.THOUGHT     -> Icons.Default.Psychology
                AgentStepType.VERIFICATION -> Icons.Default.CheckCircle
                else                      -> Icons.Default.Info
            }
            val tint = when (step.type) {
                AgentStepType.COMMAND_RUN  -> Color(0xFF58A6FF)
                AgentStepType.VERIFICATION -> Color(0xFF3FB950)
                AgentStepType.DIFF_UPDATE  -> Color(0xFFE3B341)
                else                       -> Color(0xFF8B949E)
            }

            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                text = step.title,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = Color(0xFFC9D1D9)
            )
        }

        if (step.detail.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                color = Color(0xFF09080A),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.6.dp, Color(0xFF21262D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = step.detail,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = Color(0xFF8B949E),
                    modifier = Modifier.padding(6.dp)
                )
            }
        }
    }
}

/**
 * Quick Action Chip Button
 */
@Composable
private fun QuickActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color(0xFF21262D),
        border = BorderStroke(0.8.dp, Color(0xFF30363D)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF58A6FF),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                fontFamily = AloneFonts.Subtext,
                fontSize = 12.sp,
                color = Color(0xFFC9D1D9)
            )
        }
    }
}

/**
 * Dialog to Review Verification Reports / Diffs
 */
@Composable
private fun ArtifactReviewDialog(
    artifact: AntigravityArtifact,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B22),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF3FB950)
                )
                Text(
                    text = artifact.title,
                    fontFamily = AloneFonts.MainHeading,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color(0xFFF0F6FC)
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "File: ${artifact.filePath}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFF58A6FF)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color(0xFF09080A),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.8.dp, Color(0xFF30363D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = artifact.summary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = Color(0xFFC9D1D9),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF58A6FF))
            }
        }
    )
}
