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
        // Clean, minimal, translucent top bar respecting system insets.
        // =====================================================================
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
                val listState = rememberLazyListState()
                LaunchedEffect(uiState.messages.size) {
                    if (uiState.messages.isNotEmpty()) {
                        listState.animateScrollToItem(uiState.messages.size - 1)
                    }
                }

                // Frosted Glass Chat Container
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0x660C1420),
                    border = BorderStroke(1.dp, Color(0x38FFFFFF)),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // Header: Chat Title + Workspace + Antigravity Telemetry Pill + New Chat button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Antigravity Cloud Agent",
                                    fontFamily = AloneFonts.MainHeading,
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color(0xFFF0F6FC)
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
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    onClick = { controller.toggleIdeMirror() },
                                    color = if (uiState.isIdeMirrorActive) Color(0x3300E5FF) else Color(0x22FFFFFF),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.8.dp, if (uiState.isIdeMirrorActive) Color(0xFF00E5FF) else Color(0x44FFFFFF))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (uiState.isIdeMirrorActive) Color(0xFF00E5FF) else Color(0xFF8B949E))
                                        )
                                        Text(
                                            text = if (uiState.isIdeMirrorActive) "IDE Mirror" else "Local",
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (uiState.isIdeMirrorActive) Color(0xFF00E5FF) else Color(0xFF8B949E)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { cloudClient.refreshStatusInBackground() },
                                    color = Color(0x22238636),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.8.dp, Color(0xFF3FB950))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (workerState.isOnline) Color(0xFF3FB950) else Color(0xFFF85149))
                                        )
                                        Text(
                                            text = if (workerState.isOnline) "${workerState.latencyMs}ms · agy v${workerState.cliVersion}" else "OFFLINE",
                                            fontFamily = AloneFonts.Subtext,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (workerState.isOnline) Color(0xFF3FB950) else Color(0xFFF85149)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { controller.startNewRagChat() },
                                    color = Color(0x26FFFFFF),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.8.dp, Color(0x44FFFFFF))
                                ) {
                                    Text(
                                        text = "+ New Chat",
                                        fontFamily = AloneFonts.Subtext,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.sp,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        // Scrollable cross-chat messages (Full Antigravity Agent Cards + User Bubbles)
                        if (uiState.messages.isNotEmpty()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 140.dp, max = 380.dp)
                                    .padding(bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                items(uiState.messages, key = { it.id }) { turn ->
                                    if (turn.role == "user") {
                                        AssistantUserInputBubble(turn = turn)
                                    } else {
                                        AssistantAntigravityOutputCard(
                                            turn = turn,
                                            onReviewArtifact = { artifact ->
                                                selectedArtifactForModal = artifact
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Quick Antigravity directive pills inside Chat Drawer
                        androidx.compose.foundation.lazy.LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item {
                                Surface(
                                    onClick = { controller.refreshIdeTurns() },
                                    color = Color(0x33101826),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.8.dp, Color(0xFF00E5FF))
                                ) {
                                    Text(
                                        text = "⚡ Sync IDE",
                                        fontFamily = AloneFonts.Subtext,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF00E5FF),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            item {
                                Surface(
                                    onClick = { controller.submitQuery("inspect git status and active workspace", mode = "chat", speakReply = !uiState.isMuted) },
                                    color = Color(0x33101826),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.8.dp, Color(0x4400E5FF))
                                ) {
                                    Text(
                                        text = "<> Git Status",
                                        fontFamily = AloneFonts.Subtext,
                                        fontSize = 11.sp,
                                        color = Color(0xFF00E5FF),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            item {
                                Surface(
                                    onClick = { controller.submitQuery("verify build integrity and test status", mode = "chat", speakReply = !uiState.isMuted) },
                                    color = Color(0x33101826),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.8.dp, Color(0x4410B981))
                                ) {
                                    Text(
                                        text = "✔ Verify Build",
                                        fontFamily = AloneFonts.Subtext,
                                        fontSize = 11.sp,
                                        color = Color(0xFF34D399),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            item {
                                Surface(
                                    onClick = { controller.submitQuery("check Antigravity bridge status", mode = "chat", speakReply = !uiState.isMuted) },
                                    color = Color(0x33101826),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.8.dp, Color(0x44FFFFFF))
                                ) {
                                    Text(
                                        text = "⚡ Bridge Telemetry",
                                        fontFamily = AloneFonts.Subtext,
                                        fontSize = 11.sp,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            item {
                                Surface(
                                    onClick = { controller.submitQuery("inspect active workspace and git branch", mode = "chat", speakReply = !uiState.isMuted) },
                                    color = Color(0x33101826),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.8.dp, Color(0x44FFA726))
                                ) {
                                    Text(
                                        text = "📦 Workspace",
                                        fontFamily = AloneFonts.Subtext,
                                        fontSize = 11.sp,
                                        color = Color(0xFFFFA726),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // Text input row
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
                                        text = "Send task or instruction to Antigravity...",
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
                                            controller.submitQuery(clean, mode = "chat", speakReply = !uiState.isMuted)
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
                                            controller.submitQuery(clean, mode = "chat", speakReply = !uiState.isMuted)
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
                                        "Google Antigravity agy v1.5.14"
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
                                        text = uiState.primaryDisplayText,
                                        fontFamily = AloneFonts.MainHeading,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        lineHeight = 25.sp,
                                        color = Color(0xFFF8FAFC)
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

                            Spacer(modifier = Modifier.height(14.dp))

                            // Antigravity Agent & Intelligence Quick Action Pills
                            androidx.compose.foundation.lazy.LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    SuggestionChip(
                                        text = "<> Inspect git status",
                                        onClick = {
                                            controller.submitQuery("inspect git status and active workspace", mode = "chat", speakReply = !uiState.isMuted)
                                        }
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        text = "✔ Verify build integrity",
                                        onClick = {
                                            controller.submitQuery("verify build integrity and test status", mode = "chat", speakReply = !uiState.isMuted)
                                        }
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        text = "⚡ Bridge & agy CLI",
                                        onClick = {
                                            controller.submitQuery("check Antigravity bridge status", mode = "chat", speakReply = !uiState.isMuted)
                                        }
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        text = "📦 Active Workspace",
                                        onClick = {
                                            controller.submitQuery("inspect active workspace and git branch", mode = "chat", speakReply = !uiState.isMuted)
                                        }
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        text = "🔋 Device Status",
                                        onClick = {
                                            controller.submitQuery("check device status and battery", mode = "chat", speakReply = !uiState.isMuted)
                                        }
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
 * Antigravity Agent Output Card (Live Steps, Diff Capsule, Synthesis Output)
 */
@Composable
private fun AssistantAntigravityOutputCard(
    turn: AssistantChatTurn,
    onReviewArtifact: (AntigravityArtifact) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF161B22),
        border = BorderStroke(0.8.dp, Color(0xFF30363D))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header: Model Badge + Status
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
                                .background(Color(0xFF3FB950))
                        )
                        Text(
                            text = turn.modelName ?: "Google Antigravity agy v1.5.14",
                            fontFamily = AloneFonts.Subtext,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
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
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = statusColor
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 1. Thinking & Execution Steps Accordion
            if (turn.steps.isNotEmpty()) {
                var isExpanded by remember { mutableStateOf(turn.status == AntigravityTurnStatus.STREAMING) }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(0.6.dp, Color(0xFF21262D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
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
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Agent Execution Steps (${turn.steps.size})",
                                    fontFamily = AloneFonts.Subtext,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color(0xFFC9D1D9)
                                )
                            }

                            if (turn.status == AntigravityTurnStatus.STREAMING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.8.dp,
                                    color = Color(0xFF58A6FF)
                                )
                            }
                        }

                        if (isExpanded) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                turn.steps.forEach { step ->
                                    AssistantAgentStepRow(step = step)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // 2. Main Markdown Output / Synthesis Text
            if (turn.content.isNotBlank()) {
                Text(
                    text = turn.content,
                    fontFamily = AloneFonts.MainHeading,
                    fontStyle = FontStyle.Italic,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Color(0xFFE6EDF3)
                )
            }

            // 3. Artifact / Diff Capsule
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
    }
}

/**
 * Single Agent Step Row inside Accordion
 */
@Composable
private fun AssistantAgentStepRow(step: AntigravityAgentStep) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF161B22), RoundedCornerShape(6.dp))
            .padding(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val icon = when (step.type) {
                AgentStepType.COMMAND_RUN  -> Icons.Default.Terminal
                AgentStepType.TOOL_CALL    -> Icons.Default.Build
                AgentStepType.DIFF_UPDATE  -> Icons.Default.Difference
                AgentStepType.THOUGHT      -> Icons.Default.Psychology
                AgentStepType.VERIFICATION -> Icons.Default.CheckCircle
                else                       -> Icons.Default.CheckCircle
            }
            val tint = when (step.type) {
                AgentStepType.COMMAND_RUN  -> Color(0xFF58A6FF)
                AgentStepType.VERIFICATION -> Color(0xFF3FB950)
                AgentStepType.DIFF_UPDATE  -> Color(0xFFE3B341)
                else                       -> Color(0xFF8B949E)
            }

            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Text(
                text = step.title,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontSize = 11.sp,
                color = Color(0xFFC9D1D9)
            )
        }

        if (step.detail.isNotBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Surface(
                color = Color(0xFF09080A),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.6.dp, Color(0xFF21262D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = step.detail,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = Color(0xFF8B949E),
                    modifier = Modifier.padding(5.dp)
                )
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
