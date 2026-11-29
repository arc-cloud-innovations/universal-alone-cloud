package com.alone.assistant.digital

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.alone.cloud.AgentStepType
import com.alone.cloud.AntigravityAgentStep
import com.alone.cloud.AntigravityArtifact
import com.alone.cloud.AntigravityTurnStatus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.alone.ui.theme.AloneFonts
import org.json.JSONObject

/**
 * Lightweight JavaScript bridge for the 3D Liquid Intelligence Core.
 */
class AloneOrbJsBridge(
    private val onToggleMic: () -> Unit,
    private val onCoreReadyCallback: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun toggleVoiceMic() {
        mainHandler.post { onToggleMic() }
    }

    @JavascriptInterface
    fun onCoreReady() {
        mainHandler.post { onCoreReadyCallback() }
    }
}

/**
 * ALONE — TRANSPARENT LIQUID INTELLIGENCE UI
 *
 * Premium Transparent Glassmorphism Voice Assistant Screen:
 * - 100% transparent activity canvas reflecting opened applications & underlying screen.
 * - Layered frosted-glass surfaces, atmospheric lighting depth, and subtle blur.
 * - Translucent information cards with rounded corners (24dp) and delicate lighting highlights.
 * - Dynamic 3D Liquid Intelligence Voice Orb (Three.js fluid wave simulation).
 * - Complete preservation of ALONE Assistant Brain: Mistral inference, RAG memory continuity,
 *   tool execution, TTS voice output, and cross-chat memory management.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AloneNeuralCoreScreen(
    autoStartListening: Boolean = false,
    startExpandedTerminal: Boolean = false,
    transparentOverlay: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onNavigateRoute: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val controller = remember { AloneDigitalAssistantController.getInstance(context) }
    val uiState by controller.uiState.collectAsState()
    val cloudClient = remember { com.alone.cloud.AntigravityCloudClient.getInstance(context) }
    val workerState by cloudClient.connectionState.collectAsState()

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isOrbReady by remember { mutableStateOf(false) }
    var showRagChatBar by remember { mutableStateOf(startExpandedTerminal) }
    var chatInput by remember { mutableStateOf("") }
    var selectedArtifactForModal by remember { mutableStateOf<com.alone.cloud.AntigravityArtifact?>(null) }
    var selectedPdfForPreview by remember { mutableStateOf<GeneratedPdfReport?>(null) }
    var showHistoryModal by remember { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            controller.startListening()
        }
    }

    fun triggerMicWithPermissionCheck() {
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudio) {
            controller.onMicButtonPressed()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun evalOrbJs(js: String) {
        val wv = webViewRef ?: return
        if (!isOrbReady) return
        wv.post {
            try {
                wv.evaluateJavascript(js, null)
            } catch (e: Exception) {
                Log.w("AloneLiquidOrb", "JS eval error: ${e.message}")
            }
        }
    }

    DisposableEffect(Unit) {
        controller.attachNavigationCallback(onNavigateRoute)
        onDispose {
            controller.attachNavigationCallback(null)
            controller.cancelActiveInferenceAndAudio()
        }
    }

    LaunchedEffect(isOrbReady, autoStartListening) {
        if (isOrbReady && autoStartListening) {
            triggerMicWithPermissionCheck()
        }
    }

    LaunchedEffect(startExpandedTerminal, uiState.isChatOpen) {
        if (startExpandedTerminal || uiState.isChatOpen) {
            showRagChatBar = true
        }
    }

    // Drive 3D liquid intelligence core from assistant phase & live audio RMS
    LaunchedEffect(isOrbReady, uiState.phase) {
        if (!isOrbReady) return@LaunchedEffect
        val pQ = JSONObject.quote(uiState.phase.name)
        evalOrbJs("window.aloneBridge && window.aloneBridge.setPhase($pQ);")
    }

    LaunchedEffect(isOrbReady, uiState.audioLevel) {
        if (!isOrbReady) return@LaunchedEffect
        evalOrbJs("window.aloneBridge && window.aloneBridge.setAudioLevel(${uiState.audioLevel});")
    }

    val jsBridge = remember {
        AloneOrbJsBridge(
            onToggleMic = { triggerMicWithPermissionCheck() },
            onCoreReadyCallback = { isOrbReady = true }
        )
    }

    // Subtle breathing pulse for mic privacy indicator
    val infiniteTransition = rememberInfiniteTransition(label = "LiquidGlow")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Pulse"
    )

    val rootBg = if (transparentOverlay) Color.Transparent else Color(0xFF060910)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBg)
            .imePadding()
    ) {
        // =====================================================================
        // 1. Layered Atmospheric Translucent Scrim
        // Allows opened applications or home wallpaper to reflect through while
        // maintaining high readability and contrast for text and controls.
        // =====================================================================
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0x28000000),   // sheer transparent top
                            0.35f to Color(0x44080D18),  // subtle dark glass depth
                            0.70f to Color(0x8804070E),  // frosted gradient transition
                            1.0f to Color(0xD9020408)   // comfortable deep scrim at bottom
                        )
                    )
                )
                .clickable(
                    enabled = transparentOverlay && !showRagChatBar,
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                ) {
                    controller.cancelActiveInferenceAndAudio()
                    onNavigateBack()
                }
        )

        // =====================================================================
        // 2. Liquid Lighting Halo behind the Voice Orb
        // Dynamic soft radial ambient glow that pulsates with voice activity.
        // =====================================================================
        val haloColor = when (uiState.phase) {
            DigitalAssistantPhase.LISTENING -> Color(0x55FF1533)
            DigitalAssistantPhase.THINKING  -> Color(0x4400E5FF)
            DigitalAssistantPhase.SPEAKING  -> Color(0x5CFF2E4D)
            else                            -> Color(0x1EFF1533)
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp)
                .size(240.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(haloColor, Color.Transparent)
                    )
                )
        )

        // =====================================================================
        // 3. Top Area — ALONE Identity & Real Microphone Privacy Indicator
        // Hidden while expanded Chat Panel is open so headers never overlap.
        // =====================================================================
        if (!showRagChatBar) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // ALONE Identity
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Minimalist glowing emblem
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0x33141B28))
                        .border(BorderStroke(0.8.dp, Color(0x44FFFFFF)), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "A",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        fontFamily = AloneFonts.MainHeading
                    )
                }

                Column {
                    Text(
                        text = "ALONE",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        fontFamily = AloneFonts.MainHeading,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "Liquid Intelligence",
                        color = Color(0xFFBAC5D6),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = AloneFonts.Subtext,
                        letterSpacing = 0.2.sp
                    )
                }
            }

            // Real Microphone & Assistant Status Indicator Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isListening = uiState.phase == DigitalAssistantPhase.LISTENING
                val dotColor = when (uiState.phase) {
                    DigitalAssistantPhase.LISTENING -> Color(0xFF10B981) // Green recording indicator
                    DigitalAssistantPhase.THINKING  -> Color(0xFF00E5FF) // Cyan thinking indicator
                    DigitalAssistantPhase.SPEAKING  -> Color(0xFFFF1533) // Crimson speaking indicator
                    else                            -> Color(0xFF34D399) // Emerald ready indicator
                }
                val statusLabel = when (uiState.phase) {
                    DigitalAssistantPhase.LISTENING -> "RECORDING"
                    DigitalAssistantPhase.THINKING  -> "THINKING"
                    DigitalAssistantPhase.SPEAKING  -> "SPEAKING"
                    else                            -> "ONLINE"
                }

                Surface(
                    color = Color(0x33141E2D),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.8.dp, Color(0x38FFFFFF))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .then(if (isListening) Modifier.scale(pulseScale) else Modifier)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = statusLabel,
                            color = Color(0xFFE2E8F0),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = AloneFonts.Subtext,
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                // Minimal Top Close Icon
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0x2BFFFFFF))
                        .clickable {
                            controller.cancelActiveInferenceAndAudio()
                            onNavigateBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss Assistant",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        }

        // =====================================================================
        // 4. Main Area — Intelligence Visualization & Frosted Glass Cards
        // (Inspired by Reference Image 1 with translucent cards & reticle depth)
        // =====================================================================
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val hasDisplayText = uiState.primaryDisplayText.isNotBlank() ||
                uiState.secondaryDisplayText.isNotBlank() ||
                !uiState.errorText.isNullOrBlank() ||
                uiState.phase != DigitalAssistantPhase.IDLE

            // -----------------------------------------------------------------
            // A. Expandable Cross-Chat RAG Drawer (toggled via `+`)
            // -----------------------------------------------------------------
            AnimatedVisibility(
                visible = showRagChatBar,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
            ) {
                // Dark Frosted Document Workspace Container (Fixed Frame Size)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(540.dp)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xEB0B0F17),
                    border = BorderStroke(1.dp, Color(0x38FFFFFF)),
                    shadowElevation = 18.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        // Header: Chat Title + Workspace + Single-Line Telemetry Pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Antigravity Agent",
                                    fontFamily = AloneFonts.MainHeading,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color(0xFFF0F6FC),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Surface(
                                    color = Color(0x2800E5FF),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(0.6.dp, Color(0x6600E5FF))
                                ) {
                                    Text(
                                        text = "alone-core",
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        color = Color(0xFF00E5FF),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            val isCloudMode = !workerState.isOnline && workerState.bridgeStatus.contains("CLOUD", ignoreCase = true)
                            val pillColor = when {
                                workerState.isOnline -> Color(0xFF3FB950)
                                isCloudMode -> Color(0xFF00E5FF)
                                else -> Color(0xFFF85149)
                            }
                            Surface(
                                onClick = { cloudClient.refreshStatusInBackground() },
                                color = pillColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.8.dp, pillColor)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(pillColor)
                                    )
                                    Text(
                                        text = when {
                                            workerState.isOnline -> "v${workerState.cliVersion}"
                                            isCloudMode -> "Cloud"
                                            else -> "Offline"
                                        },
                                        fontFamily = AloneFonts.Subtext,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = pillColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        // Provider Selector Row: [ ANTIGRAVITY AGENT ] | [ ALONE BRAIN ] + New Session
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val isAgy = uiState.activeProvider == AssistantConversationProvider.ANTIGRAVITY_AGENT
                            Surface(
                                onClick = { controller.setActiveProvider(AssistantConversationProvider.ANTIGRAVITY_AGENT) },
                                color = if (isAgy) Color(0xFF0E2936) else Color(0xFF161B22),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.8.dp, if (isAgy) Color(0xFF00E5FF) else Color(0xFF30363D))
                            ) {
                                Text(
                                    text = "ANTIGRAVITY",
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (isAgy) Color(0xFF00E5FF) else Color(0xFF94A3B8),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                onClick = { controller.setActiveProvider(AssistantConversationProvider.ALONE_BRAIN) },
                                color = if (!isAgy) Color(0xFF102A1B) else Color(0xFF161B22),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.8.dp, if (!isAgy) Color(0xFF3FB950) else Color(0xFF30363D))
                            ) {
                                Text(
                                    text = "ALONE BRAIN",
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (!isAgy) Color(0xFF3FB950) else Color(0xFF94A3B8),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Surface(
                                onClick = {
                                    controller.refreshHistoryFromSupabase()
                                    showHistoryModal = true
                                },
                                color = Color(0xFF161B22),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.8.dp, Color(0xFF38BDF8).copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = if (uiState.savedHistory.isNotEmpty()) "History (${uiState.savedHistory.size})" else "History",
                                    fontFamily = AloneFonts.Subtext,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = Color(0xFF38BDF8),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                onClick = { controller.startNewAntigravityConversation() },
                                color = Color(0xFF161B22),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.8.dp, Color(0xFF30363D))
                            ) {
                                Text(
                                    text = "New Doc",
                                    fontFamily = AloneFonts.Subtext,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = Color(0xFFE2E8F0),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }

                        // Fixed Middle Viewport (fills exact fixed frame between top options & bottom input)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.messages.isEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF121822),
                                    border = BorderStroke(0.8.dp, Color(0xFF263040))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = if (uiState.activeProvider == AssistantConversationProvider.ANTIGRAVITY_AGENT)
                                                "Antigravity Document Ready" else "ALONE Brain Document Ready",
                                            fontFamily = AloneFonts.MainHeading,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = Color(0xFFF0F6FC)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Enter a task or instruction below to generate an output document.",
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 12.sp,
                                            color = Color(0xFF94A3B8),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                val latestUserTurn = uiState.messages.lastOrNull { it.role == "user" }
                                val latestPlanTurn = uiState.messages.lastOrNull { it.role == "plan" }
                                val latestOutputTurn = uiState.messages.lastOrNull { it.role != "user" && it.role != "plan" }

                                AssistantGeneratedDocumentView(
                                    promptTurn = latestUserTurn,
                                    planTurn = latestPlanTurn,
                                    outputTurn = latestOutputTurn,
                                    isGeneratingPlan = uiState.isGeneratingPlan,
                                    hasPendingPlan = !uiState.pendingPlanGoal.isNullOrBlank(),
                                    isMacOnline = workerState.isOnline,
                                    generatedPdfReport = uiState.generatedPdfReport,
                                    onApprovePlan = { controller.approvePendingPlan() },
                                    onRejectPlan = { controller.rejectPendingPlan() },
                                    onRunInCloud = { controller.runPendingPlanWithAloneBrain() },
                                    onOpenPdf = { report -> selectedPdfForPreview = report },
                                    onCopyDoc = { controller.copyActiveDocument() },
                                    onShareDoc = { controller.shareActiveDocument() },
                                    onDeleteDoc = { controller.deleteActiveDocument() },
                                    onReviewArtifact = { artifact ->
                                        selectedArtifactForModal = artifact
                                    },
                                    onCancelTask = {
                                        controller.cancelActiveTask()
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Inline Approval Required Banner (from Vercel / MCP / Daemon)
                        uiState.pendingApproval?.let { approval ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1F160A),
                                border = BorderStroke(1.dp, Color(0xFFE3B341))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Approval Required · ${approval.actionType}",
                                        fontFamily = AloneFonts.Subtext,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color(0xFFE3B341)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = approval.description,
                                        fontFamily = AloneFonts.MainHeading,
                                        fontSize = 12.sp,
                                        color = Color(0xFFE6EDF3)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            onClick = { controller.resolvePendingApproval(true) },
                                            color = Color(0xFF238636),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "Approve",
                                                fontFamily = AloneFonts.Subtext,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                        Surface(
                                            onClick = { controller.resolvePendingApproval(false) },
                                            color = Color(0xFF21262D),
                                            border = BorderStroke(0.8.dp, Color(0xFFF85149)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "Reject",
                                                fontFamily = AloneFonts.Subtext,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = Color(0xFFF85149),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Text input row (Direct connection to Antigravity Engine)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = chatInput,
                                onValueChange = { chatInput = it },
                                modifier = Modifier.weight(1f),
                                placeholder = {
                                    Text(
                                        text = "Enter task or instruction...",
                                        fontFamily = AloneFonts.Subtext,
                                        fontSize = 13.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                },
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = AloneFonts.Subtext,
                                    fontSize = 14.sp,
                                    color = Color.White
                                ),
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        val clean = chatInput.trim()
                                        if (clean.isNotEmpty()) {
                                            chatInput = ""
                                            controller.dispatchAntigravityTask(clean)
                                        }
                                    }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xCC00E5FF),
                                    unfocusedBorderColor = Color(0x38FFFFFF),
                                    focusedContainerColor = Color(0x330B111A),
                                    unfocusedContainerColor = Color(0x330B111A)
                                )
                            )

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00E5FF))
                                    .clickable {
                                        val clean = chatInput.trim()
                                        if (clean.isNotEmpty()) {
                                            chatInput = ""
                                            controller.dispatchAntigravityTask(clean)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = Color(0xFF030A14),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // B. Frosted Glass Intelligence Card (Inspired by Reference Image 1)
            // Displays greeting & quick prompts when idle, or verified AI response.
            // -----------------------------------------------------------------
            AnimatedVisibility(
                visible = !showRagChatBar,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0x660D1522),
                    border = BorderStroke(1.dp, Color(0x38FFFFFF)),
                    shadowElevation = 18.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        if (hasDisplayText) {
                            // Intelligence Routing & Tool Badges
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!uiState.githubAccountLabel.isNullOrBlank() || !uiState.activeGitHubRepo.isNullOrBlank()) {
                                    Text(
                                        text = listOfNotNull(
                                            uiState.githubAccountLabel?.let { "GitHub: $it" },
                                            uiState.activeGitHubRepo
                                        ).joinToString(" • "),
                                        color = Color(0xFF38BDF8),
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                                if (!uiState.lastActionBanner.isNullOrBlank()) {
                                    Surface(
                                        color = Color(0x3300E5FF),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.8.dp, Color(0x8800E5FF))
                                    ) {
                                        Text(
                                            text = uiState.lastActionBanner.orEmpty(),
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF00E5FF),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else if (uiState.executedTools.isNotEmpty()) {
                                    Surface(
                                        color = Color(0x284285F4),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.8.dp, Color(0x664285F4))
                                    ) {
                                        Text(
                                            text = "AUTONOMOUS TOOL · ${uiState.executedTools.first().uppercase()}",
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF8AB4F8),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else if (uiState.activeRoutingPath == "DIRECT_FAST_PATH") {
                                    Surface(
                                        color = Color(0x2800E5FF),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.8.dp, Color(0x6600E5FF))
                                    ) {
                                        Text(
                                            text = "⚡ FAST PATH · INSTANT",
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF00E5FF),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else if (uiState.ragContextHits > 0) {
                                    Surface(
                                        color = Color(0x28FF1E3C),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.8.dp, Color(0x55FF1E3C))
                                    ) {
                                        Text(
                                            text = "RAG CONTEXT · ${uiState.ragContextHits} MEMORIES",
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFF8DA1),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        color = Color(0x2800C853),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.8.dp, Color(0x6600C853))
                                    ) {
                                        Text(
                                            text = "NEURAL CORE · ACTIVE",
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF69F0AE),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                val displayModel = uiState.activeModelLabel.let { label ->
                                    val lower = label.lowercase()
                                    if (lower.contains("ministral") || lower.contains("mistral") || lower.contains("spark") || lower.contains("codestral") || lower.contains("pixtral") || label.isBlank()) {
                                        "Google Antigravity agy v1.5.17"
                                    } else {
                                        label
                                    }
                                }
                                Text(
                                    text = displayModel,
                                    fontFamily = AloneFonts.Subtext,
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }

                            // Dynamic Response Text Display
                            val resultScroll = rememberScrollState()
                            LaunchedEffect(uiState.primaryDisplayText, uiState.secondaryDisplayText) {
                                resultScroll.animateScrollTo(resultScroll.maxValue)
                            }

                            if (uiState.primaryDisplayText.isNotBlank() || uiState.secondaryDisplayText.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 180.dp)
                                        .verticalScroll(resultScroll)
                                ) {
                                    Text(
                                        text = AloneRichTextStyler.styleLine(
                                            AloneRichTextStyler.extractCleanFinalSummary(uiState.primaryDisplayText),
                                            baseColor = Color(0xFFF8FAFC),
                                            baseFont = AloneFonts.MainHeading
                                        ),
                                        fontSize = 15.sp,
                                        lineHeight = 22.sp
                                    )
                                    if (uiState.secondaryDisplayText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = uiState.secondaryDisplayText,
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 14.sp,
                                            lineHeight = 21.sp,
                                            color = Color(0xFFCAD6E2)
                                        )
                                    }
                                }
                            } else if (!uiState.errorText.isNullOrBlank()) {
                                Text(
                                    text = uiState.errorText.orEmpty(),
                                    fontFamily = AloneFonts.Subtext,
                                    fontSize = 14.sp,
                                    color = Color(0xFFFF8A98)
                                )
                            }
                        } else {
                            // Default Greeting State matching Reference Image 1 Layout
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0x38FFFFFF))
                                        .border(BorderStroke(1.dp, Color(0x44FFFFFF)), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = "Liquid AI",
                                        tint = Color(0xFFFF3B5C),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Hello, I am ALONE",
                                        fontFamily = AloneFonts.MainHeading,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Your Personal AI Intelligence · Ask anything or tap orb to speak.",
                                        fontFamily = AloneFonts.Subtext,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = Color(0xFFBAC7D5)
                                    )
                                }

                                // Forward Action Arrow (Matching Ref 1)
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x28FFFFFF))
                                        .clickable { showRagChatBar = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Expand Chat",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }


                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // -----------------------------------------------------------------
            // C. Voice State Status Text
            // -----------------------------------------------------------------
            val voiceStatusText = when (uiState.phase) {
                DigitalAssistantPhase.LISTENING -> "Listening... Speak now"
                DigitalAssistantPhase.THINKING  -> "Recalling RAG memory & reasoning..."
                DigitalAssistantPhase.SPEAKING  -> "Speaking response..."
                else                            -> "Tap orb or speak to begin"
            }
            val voiceStatusColor = when (uiState.phase) {
                DigitalAssistantPhase.LISTENING -> Color(0xFFFF8DA1)
                DigitalAssistantPhase.THINKING  -> Color(0xFF00E5FF)
                DigitalAssistantPhase.SPEAKING  -> Color(0xFFFF3B5C)
                else                            -> Color(0xFF94A3B8)
            }

            Text(
                text = voiceStatusText,
                fontFamily = AloneFonts.MainHeading,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = voiceStatusColor,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            // =================================================================
            // 5. Bottom Area — Voice Interaction Dock: [ + ]  [ Liquid Orb ]  [ × ]
            // Translucent floating frosted glass dock container
            // =================================================================
            Surface(
                shape = RoundedCornerShape(38.dp),
                color = Color(0x550C131F),
                border = BorderStroke(1.dp, Color(0x38FFFFFF)),
                shadowElevation = 20.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    // Left: Frosted glass circular `+` button (Toggles RAG Chat Drawer)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color(0x28FFFFFF))
                            .border(BorderStroke(0.8.dp, Color(0x40FFFFFF)), CircleShape)
                            .clickable { showRagChatBar = !showRagChatBar },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "RAG Chat & New Chat",
                            tint = if (showRagChatBar) Color(0xFFFF3B5C) else Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Center: 76dp Dynamic 3D Liquid Intelligence Voice Orb
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .shadow(
                                elevation = 18.dp,
                                shape = CircleShape,
                                ambientColor = Color(0xFFFF1533),
                                spotColor = Color(0xFFFF1533)
                            )
                            .clip(CircleShape)
                            .background(Color.Transparent)
                            .border(
                                width = if (uiState.phase == DigitalAssistantPhase.LISTENING) 1.6.dp else 0.9.dp,
                                color = if (uiState.phase == DigitalAssistantPhase.LISTENING) {
                                    Color(0xEEFF3855)
                                } else {
                                    Color(0x66FF1533)
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    setBackgroundColor(AndroidColor.TRANSPARENT)
                                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                    isHorizontalScrollBarEnabled = false
                                    isVerticalScrollBarEnabled = false

                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        allowFileAccess = true
                                        cacheMode = WebSettings.LOAD_DEFAULT
                                        useWideViewPort = true
                                        loadWithOverviewMode = true
                                    }

                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            isOrbReady = true
                                        }
                                    }

                                    addJavascriptInterface(jsBridge, "AloneAndroid")
                                    loadUrl("file:///android_asset/alone_neural_core.html")
                                    webViewRef = this
                                }
                            },
                            onRelease = { wv ->
                                try {
                                    wv.removeJavascriptInterface("AloneAndroid")
                                    wv.stopLoading()
                                    wv.destroy()
                                } catch (_: Exception) {}
                                webViewRef = null
                                isOrbReady = false
                            }
                        )
                    }

                    // Right: Frosted glass circular `×` close button
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color(0x28FFFFFF))
                            .border(BorderStroke(0.8.dp, Color(0x40FFFFFF)), CircleShape)
                            .clickable {
                                if (showRagChatBar) {
                                    showRagChatBar = false
                                } else {
                                    val cancelled = controller.onCancelPressed()
                                    if (!cancelled) {
                                        onNavigateBack()
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Modal dialog for reviewing artifact / verification reports
        selectedArtifactForModal?.let { artifact ->
            AssistantArtifactReviewDialog(
                artifact = artifact,
                onDismiss = { selectedArtifactForModal = null }
            )
        }

        // In-app PDF viewer modal for the full-lifecycle ALONE Execution Report
        selectedPdfForPreview?.let { report ->
            AssistantPdfPreviewDialog(
                report = report,
                onDismiss = { selectedPdfForPreview = null }
            )
        }

        // Past Conversations History Modal (Open, Copy, Share, Delete per conversation)
        if (showHistoryModal) {
            AssistantHistoryDialog(
                items = uiState.savedHistory,
                onOpen = { item ->
                    controller.openSavedConversation(item)
                    showHistoryModal = false
                },
                onCopy = { item -> controller.copySavedConversation(item) },
                onShare = { item -> controller.shareSavedConversation(item) },
                onDelete = { item -> controller.deleteSavedConversation(item.id) },
                onDismiss = { showHistoryModal = false }
            )
        }
    }
}

/**
 * Generated Document Workspace — replaces chat bubbles with a structured,
 * scrollable output document driven by the user's latest prompt & agent output.
 */
@Composable
private fun AssistantGeneratedDocumentView(
    promptTurn: AssistantChatTurn?,
    planTurn: AssistantChatTurn?,
    outputTurn: AssistantChatTurn?,
    isGeneratingPlan: Boolean = false,
    hasPendingPlan: Boolean = false,
    isMacOnline: Boolean = true,
    generatedPdfReport: GeneratedPdfReport? = null,
    onApprovePlan: () -> Unit = {},
    onRejectPlan: () -> Unit = {},
    onRunInCloud: () -> Unit = {},
    onOpenPdf: (GeneratedPdfReport) -> Unit = {},
    onCopyDoc: () -> Unit = {},
    onShareDoc: () -> Unit = {},
    onDeleteDoc: () -> Unit = {},
    onReviewArtifact: (AntigravityArtifact) -> Unit,
    onCancelTask: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isStreaming = outputTurn?.status == AntigravityTurnStatus.STREAMING
    val isFailed = outputTurn?.status == AntigravityTurnStatus.FAILED
    val docScroll = rememberScrollState()

    LaunchedEffect(outputTurn?.content, outputTurn?.status) {
        if (isStreaming) {
            docScroll.animateScrollTo(docScroll.maxValue)
        }
    }

    val statusText = when {
        isGeneratingPlan -> "PLANNING"
        hasPendingPlan -> "AWAITING APPROVAL"
        outputTurn == null -> "PREPARING"
        isStreaming -> "GENERATING"
        isFailed -> "FAILED"
        outputTurn.latencyMs > 0 -> "COMPLETED · ${outputTurn.latencyMs / 1000}s"
        else -> "COMPLETED"
    }
    val statusColor = when {
        isGeneratingPlan -> Color(0xFF00E5FF)
        hasPendingPlan -> Color(0xFFE3B341)
        outputTurn == null || isStreaming -> Color(0xFF58A6FF)
        isFailed -> Color(0xFFF85149)
        else -> Color(0xFF3FB950)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF11161F),
        border = BorderStroke(0.9.dp, Color(0xFF283344))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(docScroll)
                .padding(14.dp)
        ) {
            // ── Document Header ───────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        contentDescription = "Generated Document",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Generated Output Document",
                            fontFamily = AloneFonts.MainHeading,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFFF0F6FC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val timestampStr = (outputTurn ?: promptTurn)?.timestampMs?.let {
                            java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it))
                        } ?: ""
                        Text(
                            text = "${outputTurn?.modelName ?: "agy v1.5.17"}${if (timestampStr.isNotEmpty()) " · $timestampStr" else ""}",
                            fontFamily = AloneFonts.Subtext,
                            fontSize = 10.sp,
                            color = Color(0xFF8B949E),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isStreaming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(11.dp),
                            strokeWidth = 1.6.dp,
                            color = Color(0xFF58A6FF)
                        )
                        if (onCancelTask != null) {
                            Surface(
                                onClick = onCancelTask,
                                color = Color(0x22F85149),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.6.dp, Color(0xFFF85149))
                            ) {
                                Text(
                                    text = "Stop",
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = Color(0xFFF85149),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(0.7.dp, statusColor.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = statusText,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = statusColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // ── Document Request / Prompt Metadata ────────────────────────
            promptTurn?.content?.trim()?.takeIf { it.isNotEmpty() }?.let { promptText ->
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0B1018),
                    border = BorderStroke(0.6.dp, Color(0xFF212B3A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            text = "TASK INPUT",
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = Color(0xFF58A6FF)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = promptText,
                            fontFamily = AloneFonts.Subtext,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = Color(0xFFD2DCE8)
                        )
                    }
                }
            }

            // ── Divider ───────────────────────────────────────────────────
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(Color(0xFF242F40))
            )
            Spacer(modifier = Modifier.height(12.dp))

            // ── Document Body (Formatted Output) ──────────────────────────
            val rawOutput = outputTurn?.content?.trim().orEmpty()
            val cleanBody = if (rawOutput.startsWith("Dispatching") || rawOutput.startsWith("⚡")) {
                ""
            } else {
                rawOutput
            }

            if (cleanBody.isNotEmpty()) {
                FormattedDocumentBody(text = cleanBody)
            } else if (isGeneratingPlan) {
                Text(
                    text = "Antigravity Agent is inspecting the workspace to design a task-specific Implementation Plan...",
                    fontFamily = AloneFonts.Subtext,
                    fontSize = 12.sp,
                    color = Color(0xFF00E5FF)
                )
            } else if (hasPendingPlan) {
                Text(
                    text = "Review the Implementation Plan below and tap Proceed to execute, or Reject to cancel.",
                    fontFamily = AloneFonts.Subtext,
                    fontSize = 12.sp,
                    color = Color(0xFFE3B341)
                )
            } else if (isStreaming || outputTurn == null) {
                Text(
                    text = "Generating document from task output...",
                    fontFamily = AloneFonts.Subtext,
                    fontSize = 12.sp,
                    color = Color(0xFF8B949E)
                )
            }

            // ── Antigravity Plan Designing Structure (shown ONLY while planning / awaiting approval / streaming) ──
            val isCompletedDoc = !isGeneratingPlan && !hasPendingPlan && !isStreaming && cleanBody.isNotEmpty()
            if (!isCompletedDoc) {
                planTurn?.content?.trim()?.takeIf { it.isNotEmpty() }?.let { planText ->
                    var expandPlan by remember(planTurn.id, isStreaming, cleanBody.isEmpty(), hasPendingPlan) {
                        mutableStateOf(hasPendingPlan || isStreaming || cleanBody.isEmpty())
                    }
                val stepLines = remember(planText) {
                    planText.lines()
                        .map { it.trim() }
                        .filter { it.matches(Regex("^\\d+\\.\\s+.*")) }
                }
                val activeStepIndex = remember(outputTurn?.steps?.size, isStreaming, isFailed, cleanBody) {
                    when {
                        !isStreaming && !isFailed && cleanBody.isNotEmpty() -> stepLines.size
                        isFailed -> (outputTurn?.steps?.size ?: 0).coerceAtMost((stepLines.size - 1).coerceAtLeast(0))
                        else -> (outputTurn?.steps?.size ?: 0).coerceAtMost((stepLines.size - 1).coerceAtLeast(0))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    onClick = { expandPlan = !expandPlan },
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0C121C),
                    border = BorderStroke(0.7.dp, Color(0xFF1F2D40)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isStreaming) Color(0xFF58A6FF) else Color(0xFF3FB950))
                                )
                                Text(
                                    text = if (stepLines.isNotEmpty()) {
                                        "Implementation Plan (${stepLines.size} steps)"
                                    } else {
                                        "Implementation Plan"
                                    },
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color(0xFF79C0FF)
                                )
                            }
                            Icon(
                                imageVector = if (expandPlan) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = "Toggle Plan",
                                tint = Color(0xFF58A6FF),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (expandPlan) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                var stepCounter = 0
                                planText.lines().forEach { rawLine ->
                                    val line = rawLine.trim()
                                    when {
                                        line.isEmpty() -> Spacer(modifier = Modifier.height(2.dp))
                                        line.startsWith("### ") || line.startsWith("## ") || line.startsWith("# ") -> {
                                            val heading = line.removePrefix("### ").removePrefix("## ").removePrefix("# ").uppercase()
                                            val headingColor = when {
                                                heading.contains("STEP") -> Color(0xFF34D399)
                                                heading.contains("FINDING") || heading.contains("CONTEXT") -> Color(0xFF818CF8)
                                                heading.contains("VERIF") -> Color(0xFF38BDF8)
                                                else -> Color(0xFF00E5FF)
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(3.dp)
                                                        .height(11.dp)
                                                        .background(headingColor, RoundedCornerShape(2.dp))
                                                )
                                                Text(
                                                    text = heading,
                                                    fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 10.sp,
                                                    letterSpacing = 0.8.sp,
                                                    color = headingColor
                                                )
                                            }
                                        }
                                        line.matches(Regex("^\\d+\\.\\s+.*")) -> {
                                            val idx = stepCounter++
                                            val stepNum = idx + 1
                                            val stepBody = line.replaceFirst(Regex("^\\d+\\.\\s+"), "")
                                            val isDoneStep = !isStreaming && !isFailed && cleanBody.isNotEmpty() || idx < activeStepIndex
                                            val isCurrentStep = isStreaming && idx == activeStepIndex
                                            val isFailedStep = isFailed && idx == activeStepIndex
                                            val (iconChar, accentColor, textTint) = when {
                                                isFailedStep -> Triple("✕", Color(0xFFF85149), Color(0xFFFFB4A9))
                                                isDoneStep -> Triple("✓", Color(0xFF34D399), Color(0xFFE6EDF3))
                                                isCurrentStep -> Triple("●", Color(0xFF38BDF8), Color(0xFFF8FAFC))
                                                else -> Triple("○", Color(0xFF34D399), Color(0xFFE2E8F0))
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFF0A101A),
                                                border = BorderStroke(0.7.dp, accentColor.copy(alpha = 0.35f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    Surface(
                                                        color = accentColor.copy(alpha = 0.16f),
                                                        shape = RoundedCornerShape(5.dp),
                                                        border = BorderStroke(0.6.dp, accentColor.copy(alpha = 0.55f))
                                                    ) {
                                                        Text(
                                                            text = "$iconChar STEP $stepNum",
                                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 9.sp,
                                                            color = accentColor,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = AloneRichTextStyler.styleLine(
                                                            stepBody,
                                                            baseColor = textTint,
                                                            baseFont = androidx.compose.ui.text.font.FontFamily.SansSerif
                                                        ),
                                                        fontWeight = FontWeight.Medium,
                                                        fontSize = 12.sp,
                                                        lineHeight = 18.sp,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                        line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                                            val bulletBody = line.drop(2).trim()
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Text(
                                                    text = "•",
                                                    fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF818CF8)
                                                )
                                                Text(
                                                    text = AloneRichTextStyler.styleLine(
                                                        bulletBody,
                                                        baseColor = Color(0xFFD2DCE8),
                                                        baseFont = androidx.compose.ui.text.font.FontFamily.SansSerif
                                                    ),
                                                    fontSize = 11.5.sp,
                                                    lineHeight = 17.sp,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                        else -> {
                                            Text(
                                                text = AloneRichTextStyler.styleLine(
                                                    line,
                                                    baseColor = Color(0xFFE2E8F0),
                                                    baseFont = androidx.compose.ui.text.font.FontFamily.SansSerif
                                                ),
                                                fontSize = 12.sp,
                                                lineHeight = 18.sp
                                            )
                                        }
                                    }
                                }
                                if (hasPendingPlan) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            onClick = onApprovePlan,
                                            color = Color(0xFF238636),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "Proceed",
                                                fontFamily = AloneFonts.Subtext,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                            )
                                        }
                                        Surface(
                                            onClick = onRejectPlan,
                                            color = Color(0xFF21262D),
                                            border = BorderStroke(0.8.dp, Color(0xFFF85149)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "Reject",
                                                fontFamily = AloneFonts.Subtext,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = Color(0xFFF85149),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            // ── Antigravity-Style Collapsed Execution Telemetry (hidden once PDF report is ready) ──
            if (!isCompletedDoc && outputTurn != null && outputTurn.steps.isNotEmpty()) {
                var expandSteps by remember { mutableStateOf(false) }
                val secs = (outputTurn.latencyMs / 1000L).coerceAtLeast(1L)
                val telemetryLabel = if (isStreaming) {
                    "Working · Execution Details (${outputTurn.steps.size})"
                } else {
                    "Worked for ${secs}s · Execution Details (${outputTurn.steps.size})"
                }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    onClick = { expandSteps = !expandSteps },
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(0.6.dp, Color(0xFF21262D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = telemetryLabel,
                                fontFamily = AloneFonts.Subtext,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color(0xFF8B949E)
                            )
                            Icon(
                                imageVector = if (expandSteps) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = "Toggle Steps",
                                tint = Color(0xFF58A6FF),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (expandSteps) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                outputTurn.steps.takeLast(12).forEach { st ->
                                    Text(
                                        text = "• [${st.type.name}] ${st.title}",
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = Color(0xFFC9D1D9),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── Generated PDF Document Card (Full Lifecycle: Input → Plan → Steps → Output) ──
            generatedPdfReport?.let { pdf ->
                val localCtx = androidx.compose.ui.platform.LocalContext.current
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0D1726),
                    border = BorderStroke(0.9.dp, Color(0xFF00E5FF).copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 11.dp, vertical = 9.dp),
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
                                contentDescription = "Generated PDF",
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Full Execution Report (PDF)",
                                    fontFamily = AloneFonts.MainHeading,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFFF0F6FC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pdf.fileName} · ${pdf.pageCount} page${if (pdf.pageCount == 1) "" else "s"}",
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = AloneRichTextStyler.PathColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = { onOpenPdf(pdf) },
                                color = Color(0xFF00E5FF),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "View PDF",
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = Color(0xFF030A14),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                onClick = { AlonePdfDocumentGenerator.sharePdf(localCtx, pdf.filePath) },
                                color = Color(0xFF162030),
                                border = BorderStroke(0.7.dp, Color(0xFF38BDF8)),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Share",
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = AloneRichTextStyler.UrlColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ── Document Actions (Copy / Share / Delete) ──────────────────
            if (isCompletedDoc) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onCopyDoc,
                        color = Color(0xFF161B22),
                        border = BorderStroke(0.7.dp, Color(0xFF30363D)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Copy",
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = Color(0xFFE6EDF3),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 7.dp)
                        )
                    }
                    Surface(
                        onClick = onShareDoc,
                        color = Color(0xFF161B22),
                        border = BorderStroke(0.7.dp, Color(0xFF38BDF8).copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Share",
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = AloneRichTextStyler.UrlColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 7.dp)
                        )
                    }
                    Surface(
                        onClick = onDeleteDoc,
                        color = Color(0xFF1F1215),
                        border = BorderStroke(0.7.dp, Color(0xFFF85149).copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Delete",
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = Color(0xFFF85149),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 7.dp)
                        )
                    }
                }
            }

            // ── Verification Report / Diff Attachment ─────────────────────
            outputTurn?.artifact?.let { artifact ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(0.6.dp, Color(0xFF30363D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "Artifact",
                                tint = Color(0xFF58A6FF),
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = artifact.title,
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color(0xFFF0F6FC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (artifact.linesAdded > 0 || artifact.linesRemoved > 0) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "+${artifact.linesAdded}",
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = Color(0xFF3FB950)
                                        )
                                        Text(
                                            text = "-${artifact.linesRemoved}",
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = Color(0xFFF85149)
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            onClick = { onReviewArtifact(artifact) },
                            color = Color(0xFF21262D),
                            border = BorderStroke(0.6.dp, Color(0xFF30363D)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Review",
                                fontFamily = AloneFonts.Subtext,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = Color(0xFF58A6FF),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        if (hasPendingPlan) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(Color(0xFF283344))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0D131D))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isMacOnline) {
                    Surface(
                        onClick = onRunInCloud,
                        color = Color(0xFF0E2936),
                        border = BorderStroke(0.8.dp, Color(0xFF00E5FF)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text(
                            text = "Cloud Run",
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = Color(0xFF00E5FF),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
                Surface(
                    onClick = onApprovePlan,
                    color = Color(0xFF238636),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Proceed",
                        fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                Surface(
                    onClick = onRejectPlan,
                    color = Color(0xFF21262D),
                    border = BorderStroke(0.8.dp, Color(0xFFF85149)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Reject",
                        fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color(0xFFF85149),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
        }
    }
}

/**
 * Renders markdown-like output text in clean Document format (headings, bullets,
 * fenced code blocks, and body paragraphs).
 */
@Composable
private fun FormattedDocumentBody(text: String) {
    val lines = remember(text) { text.lines() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var inCodeBlock = false
        val codeBuffer = StringBuilder()

        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                if (inCodeBlock) {
                    val code = codeBuffer.toString().trimEnd()
                    codeBuffer.clear()
                    inCodeBlock = false
                    if (code.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0A0E14),
                            border = BorderStroke(0.6.dp, Color(0xFF263040)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = code,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = Color(0xFFA5D6FF),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                } else {
                    inCodeBlock = true
                }
                return@forEach
            }

            if (inCodeBlock) {
                codeBuffer.appendLine(rawLine)
                return@forEach
            }

            when {
                trimmed.isEmpty() -> Spacer(modifier = Modifier.height(2.dp))
                trimmed.startsWith("### ") -> {
                    Text(
                        text = AloneRichTextStyler.styleLine(
                            trimmed.removePrefix("### "),
                            baseColor = AloneRichTextStyler.PlanHeadingColor,
                            baseFont = AloneFonts.MainHeading
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                trimmed.startsWith("## ") -> {
                    Text(
                        text = AloneRichTextStyler.styleLine(
                            trimmed.removePrefix("## "),
                            baseColor = AloneRichTextStyler.PlanAccentColor,
                            baseFont = AloneFonts.MainHeading
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                trimmed.startsWith("# ") -> {
                    Text(
                        text = AloneRichTextStyler.styleLine(
                            trimmed.removePrefix("# "),
                            baseColor = AloneRichTextStyler.BoldAccentColor,
                            baseFont = AloneFonts.MainHeading
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                trimmed.startsWith("> ") -> {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFF0C1420),
                        border = BorderStroke(0.7.dp, Color(0xFF294366)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = trimmed.removePrefix("> ").replace("**", ""),
                            fontFamily = AloneFonts.Subtext,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = Color(0xFFC9D1D9),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
                trimmed.startsWith("|") && trimmed.endsWith("|") && !trimmed.replace("|", "").replace("-", "").replace(":", "").isBlank() -> {
                    val cells = trimmed.trim('|').split("|").map { it.trim().replace("**", "") }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0C1119), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        cells.forEach { cell ->
                            Text(
                                text = cell,
                                fontFamily = AloneFonts.Subtext,
                                fontSize = 11.sp,
                                color = Color(0xFFD2DCE8),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                trimmed.startsWith("|") && trimmed.endsWith("|") -> {
                    // Markdown table separator row — skip visual clutter
                }
                trimmed.matches(Regex("^\\d+\\.\\s+.*")) -> {
                    val dotIdx = trimmed.indexOf('.')
                    val numPrefix = trimmed.substring(0, dotIdx + 1)
                    val itemBody = trimmed.substring(dotIdx + 1).trim().replace("**", "")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = numPrefix,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color(0xFF00E5FF)
                        )
                        Text(
                            text = AloneRichTextStyler.styleLine(itemBody),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                    val bulletBody = trimmed.drop(2).trim()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "•",
                            fontFamily = AloneFonts.Subtext,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AloneRichTextStyler.PlanAccentColor
                        )
                        Text(
                            text = AloneRichTextStyler.styleLine(bulletBody),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                else -> {
                    Text(
                        text = AloneRichTextStyler.styleLine(trimmed),
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }

        if (inCodeBlock && codeBuffer.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF0A0E14),
                border = BorderStroke(0.6.dp, Color(0xFF263040)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = codeBuffer.toString().trimEnd(),
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = Color(0xFFA5D6FF),
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

/**
 * User Input Message Bubble
 */
@Composable
private fun AssistantUserInputBubble(turn: AssistantChatTurn) {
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
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
                        text = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(turn.timestampMs)),
                        fontFamily = AloneFonts.Subtext,
                        fontSize = 10.sp,
                        color = Color(0xFF8B949E)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = turn.content,
                    fontFamily = AloneFonts.Subtext,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = Color(0xFFF0F6FC)
                )
            }
        }
    }
}

/**
 * Plan Card — shown immediately after user submits a task.
 * Displays the numbered execution plan before the agent runs.
 */
@Composable
private fun AssistantPlanCard(turn: AssistantChatTurn) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0D1A2A),
        border = BorderStroke(0.8.dp, Color(0xFF1F4E78))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF58A6FF))
                )
                Text(
                    text = "Execution Plan",
                    fontFamily = AloneFonts.Subtext,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 11.sp,
                    color = Color(0xFF58A6FF)
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "READY",
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = Color(0xFF3FB950)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Plan steps
            val steps = turn.content.lines().filter { it.isNotBlank() }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                steps.forEach { step ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF58A6FF))
                        )
                        Text(
                            text = step,
                            fontFamily = AloneFonts.MainHeading,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = Color(0xFFCDD5DF),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Antigravity Agent Output Card — simplified for phone screen.
 * Shows: model badge + live status badge + Jarvis summary only.
 * Raw execution steps are NEVER shown on the phone screen.
 */
@Composable
private fun AssistantAntigravityOutputCard(
    turn: AssistantChatTurn,
    onReviewArtifact: (AntigravityArtifact) -> Unit,
    onCancelTask: (() -> Unit)? = null
) {
    val isStreaming = turn.status == AntigravityTurnStatus.STREAMING

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF161B22),
        border = BorderStroke(0.8.dp, Color(0xFF30363D))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // ── Header: model badge + live status ──────────────────────────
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
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (isStreaming) Color(0xFF58A6FF) else Color(0xFF3FB950))
                        )
                        Text(
                            text = turn.modelName ?: "agy v1.5.17",
                            fontFamily = AloneFonts.Subtext,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            fontSize = 10.sp,
                            color = Color(0xFF3FB950),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Live status badge (replaces raw step accordion)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isStreaming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 1.6.dp,
                            color = Color(0xFF58A6FF)
                        )
                        if (onCancelTask != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Surface(
                                onClick = onCancelTask,
                                color = Color(0x22F85149),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.6.dp, Color(0xFFF85149))
                            ) {
                                Text(
                                    text = "Cancel",
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = Color(0xFFF85149),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    } else if (turn.status == AntigravityTurnStatus.FAILED) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF85149))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3FB950))
                        )
                    }
                    Text(
                        text = when (turn.status) {
                            AntigravityTurnStatus.STREAMING -> "Running"
                            AntigravityTurnStatus.FAILED    -> "FAILED"
                            else -> if (turn.latencyMs > 0) "${turn.latencyMs / 1000}s" else "Done"
                        },
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = when (turn.status) {
                            AntigravityTurnStatus.STREAMING -> Color(0xFF58A6FF)
                            AntigravityTurnStatus.FAILED    -> Color(0xFFF85149)
                            else -> Color(0xFF8B949E)
                        }
                    )
                }
            }

            // ── Jarvis summary text (shown only when available & not "dispatching…") ──
            val summaryText = turn.content.trim()
            if (summaryText.isNotBlank() &&
                !summaryText.startsWith("Dispatching") &&
                !summaryText.startsWith("⚡")
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = summaryText,
                    fontFamily = AloneFonts.MainHeading,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = Color(0xFFE6EDF3)
                )
            }

            // ── Execution Details Accordion (Collapsed by default; tap to expand) ──
            if (turn.steps.isNotEmpty()) {
                var expandSteps by remember { mutableStateOf(false) }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    onClick = { expandSteps = !expandSteps },
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(0.6.dp, Color(0xFF21262D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Execution Details (${turn.steps.size})",
                                fontFamily = AloneFonts.Subtext,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color(0xFF8B949E)
                            )
                            Icon(
                                imageVector = if (expandSteps) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = "Toggle Steps",
                                tint = Color(0xFF58A6FF),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (expandSteps) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                turn.steps.takeLast(12).forEach { st ->
                                    Text(
                                        text = "• [${st.type.name}] ${st.title}",
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = Color(0xFFC9D1D9),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── Artifact capsule (unchanged) ───────────────────────────────
            turn.artifact?.let { artifact ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(0.6.dp, Color(0xFF30363D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "Artifact",
                                tint = Color(0xFF58A6FF),
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = artifact.title,
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color(0xFFF0F6FC),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                if (artifact.linesAdded > 0 || artifact.linesRemoved > 0) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "+${artifact.linesAdded}",
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = Color(0xFF3FB950)
                                        )
                                        Text(
                                            text = "-${artifact.linesRemoved}",
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = Color(0xFFF85149)
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            onClick = { onReviewArtifact(artifact) },
                            color = Color(0xFF21262D),
                            border = BorderStroke(0.6.dp, Color(0xFF30363D)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Review",
                                fontFamily = AloneFonts.Subtext,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                fontSize = 10.sp,
                                color = Color(0xFF58A6FF),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog to Review Verification Reports / Diffs
 */
@Composable
private fun AssistantArtifactReviewDialog(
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
                    fontSize = 15.sp,
                    color = Color(0xFFF0F6FC)
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "File: ${artifact.filePath}",
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFF58A6FF)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = Color(0xFF09080A),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.8.dp, Color(0xFF30363D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = artifact.summary,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = Color(0xFFC9D1D9),
                        modifier = Modifier
                            .padding(8.dp)
                            .verticalScroll(rememberScrollState())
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

/**
 * In-app PDF Page Viewer Dialog for the full-lifecycle ALONE Execution Report.
 */
@Composable
private fun AssistantPdfPreviewDialog(
    report: GeneratedPdfReport,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pages = remember(report.filePath) {
        AlonePdfDocumentGenerator.renderPdfPages(report.filePath)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0D1117),
        title = {
            Column {
                Text(
                    text = "ALONE Execution Report",
                    fontFamily = AloneFonts.MainHeading,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(0xFF00E5FF)
                )
                Text(
                    text = "${report.fileName} · ${pages.size} page${if (pages.size == 1) "" else "s"}",
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = AloneRichTextStyler.PathColor
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (pages.isEmpty()) {
                    Text(
                        text = "Unable to render PDF pages. Tap Open to view in an external PDF reader.",
                        fontFamily = AloneFonts.Subtext,
                        fontSize = 12.sp,
                        color = Color(0xFF8B949E)
                    )
                } else {
                    pages.forEachIndexed { idx, bmp ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.8.dp, Color(0xFF30363D)),
                            color = Color(0xFF0B111A)
                        ) {
                            androidx.compose.foundation.Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "PDF Page ${idx + 1}",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = androidx.compose.ui.layout.ContentScale.FillWidth
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { AlonePdfDocumentGenerator.openExternalPdf(context, report.filePath) }) {
                    Text("Open", color = Color(0xFF38BDF8))
                }
                TextButton(onClick = { AlonePdfDocumentGenerator.sharePdf(context, report.filePath) }) {
                    Text("Share", color = Color(0xFF34D399))
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = Color(0xFFE6EDF3))
                }
            }
        }
    )
}

/**
 * Past Conversations History Modal — lists saved conversations with Open, Copy, Share, and Delete.
 */
@Composable
private fun AssistantHistoryDialog(
    items: List<AloneSavedConversation>,
    onOpen: (AloneSavedConversation) -> Unit,
    onCopy: (AloneSavedConversation) -> Unit,
    onShare: (AloneSavedConversation) -> Unit,
    onDelete: (AloneSavedConversation) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0D1117),
        title = {
            Text(
                text = "Past Conversations (${items.size})",
                fontFamily = AloneFonts.MainHeading,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Color(0xFF00E5FF)
            )
        },
        text = {
            if (items.isEmpty()) {
                Text(
                    text = "No past conversations saved yet. Run a task to generate your first report.",
                    fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items.forEach { item ->
                        val timeStr = java.text.SimpleDateFormat("dd MMM · HH:mm", java.util.Locale.getDefault())
                            .format(java.util.Date(item.timestampMs))
                        Surface(
                            onClick = { onOpen(item) },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF121822),
                            border = BorderStroke(0.7.dp, Color(0xFF283344)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = item.taskInput,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFFF0F6FC),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "$timeStr · ${item.status} · ${item.modelName}",
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 9.5.sp,
                                    color = AloneRichTextStyler.PathColor
                                )
                                if (item.finalSummary.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = item.finalSummary,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                                        fontSize = 11.sp,
                                        color = Color(0xFF94A3B8),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        onClick = { onOpen(item) },
                                        color = Color(0xFF0E2936),
                                        border = BorderStroke(0.6.dp, Color(0xFF00E5FF)),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Open",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF00E5FF),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 5.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = { onCopy(item) },
                                        color = Color(0xFF161B22),
                                        border = BorderStroke(0.6.dp, Color(0xFF30363D)),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Copy",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFE6EDF3),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 5.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = { onShare(item) },
                                        color = Color(0xFF161B22),
                                        border = BorderStroke(0.6.dp, Color(0xFF38BDF8)),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Share",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AloneRichTextStyler.UrlColor,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 5.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = { onDelete(item) },
                                        color = Color(0xFF1F1215),
                                        border = BorderStroke(0.6.dp, Color(0xFFF85149)),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Delete",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFF85149),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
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

/**
 * Frosted Glass Suggestion Chip for Quick AI Inquiries
 */
@Composable
private fun SuggestionChip(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0x26FFFFFF),
        border = BorderStroke(0.8.dp, Color(0x38FFFFFF))
    ) {
        Text(
            text = text,
            color = Color(0xFFF1F5F9),
            fontFamily = AloneFonts.Subtext,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}
