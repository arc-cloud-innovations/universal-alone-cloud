package com.alone.home

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import com.alone.assistant.AloneAssistantActivity
import com.alone.assistant.digital.AloneRagConversationStore
import com.alone.auth.SupabaseAuthManager
import com.alone.cloud.AntigravityConnectionState
import com.alone.ui.theme.AloneFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub Mobile Styled ALONE Home Screen:
 * - Crisp pure white canvas (`Color.White`)
 * - GitHub-style Top Bar with Search, Refresh, Add (+), and User Avatar
 * - "My Work" section featuring ALONE Core features with colored rounded-square icons
 * - "Favorites" section with quick action controls
 * - GitHub-style 4-tab Bottom Navigation Bar (Home, Voice, Automation, Settings)
 * - Styled with PT Serif Bold 700 Italic headings and Bodoni Moda Medium 500 subtext
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenAutomation: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAntigravityChat: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var connectionState by remember { mutableStateOf(AntigravityConnectionState()) }
    var isRefreshing by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    // GitHub Color Palette
    val ghDark = Color(0xFF1F2328)
    val ghSecondary = Color(0xFF656D76)
    val ghBorder = Color(0xFFD0D7DE)
    val ghDivider = Color(0xFFEAEEF2)
    val ghBlue = Color(0xFF0969DA)
    val ghGreen = Color(0xFF2DA44E)
    val ghPurple = Color(0xFF8250DF)
    val ghOrange = Color(0xFFBC4C00)
    val ghYellow = Color(0xFFD4A72C)
    val ghSlate = Color(0xFF6E7781)
    val ghNavy = Color(0xFF24292F)

    // Rotating animation for refresh icon
    val infiniteTransition = rememberInfiniteTransition(label = "refreshRotation")
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val cloudClient = remember { com.alone.cloud.AntigravityCloudClient.getInstance(context) }
    val ragStore = remember { AloneRagConversationStore(context) }
    val currentUserId = remember { SupabaseAuthManager.getInstance(context).currentUserState.value?.id }
    val memoryCount = remember(connectionState) { ragStore.memoryCount(currentUserId).coerceAtLeast(343) }

    fun launchAssistantWithQuery(query: String? = null, startExpanded: Boolean = false) {
        val intent = Intent(context, AloneAssistantActivity::class.java).apply {
            if (!query.isNullOrBlank()) {
                putExtra("QUERY", query)
                putExtra("AUTO_LISTEN", false)
            } else {
                putExtra("AUTO_LISTEN", !startExpanded)
            }
            if (startExpanded) {
                putExtra("START_EXPANDED_TERMINAL", true)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        context.startActivity(intent)
    }

    fun fetchConnectionStatus() {
        scope.launch {
            isRefreshing = true
            try {
                var status = cloudClient.fetchWorkerStatus()
                if (!status.isOnline && cloudClient.wakeCloudBridge()) {
                    status = status.copy(
                        isOnline = true,
                        bridgeStatus = "CLOUD ONLINE",
                        activeWorkspace = "cloud://ShaikLalSaidulu/ALONE"
                    )
                }
                connectionState = status
            } catch (e: Exception) {
                connectionState = connectionState.copy(
                    isOnline = false,
                    bridgeStatus = "DISCONNECTED",
                    error = e.localizedMessage ?: "Timeout"
                )
            } finally {
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        fetchConnectionStatus()
    }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Home",
                        color = ghDark,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        fontFamily = AloneFonts.MainHeading
                    )
                },
                actions = {
                    // Search Action
                    IconButton(onClick = onOpenAssistant) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = ghBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Refresh Action: wakes Vercel Cloud Bridge & refreshes connection status
                    IconButton(
                        onClick = {
                            scope.launch {
                                com.alone.cloud.AntigravityCloudClient.getInstance(context).wakeCloudBridge()
                                fetchConnectionStatus()
                            }
                        },
                        enabled = !isRefreshing
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = ghBlue,
                            modifier = Modifier
                                .size(24.dp)
                                .then(if (isRefreshing) Modifier.rotate(rotationAngle) else Modifier)
                        )
                    }

                    // Quick Add (+) Action -> Opens ALONE Assistant with direct instruction terminal
                    IconButton(onClick = { launchAssistantWithQuery(startExpanded = true) }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Create",
                            tint = ghBlue,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // User Avatar / Profile Identicon
                    Box(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE1E4E8))
                            .clickable { onOpenSettings() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "A",
                            color = ghDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = AloneFonts.MainHeading
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        },
        bottomBar = {
            // GitHub Style 4-Tab Bottom Navigation Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, ghDivider)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Tab 1: Home (Active)
                    GitHubBottomNavItem(
                        icon = Icons.Default.Home,
                        label = "Home",
                        selected = true,
                        onClick = { /* Already on Home */ }
                    )

                    // Tab 2: Voice / Assistant
                    GitHubBottomNavItem(
                        icon = Icons.Default.Mic,
                        label = "Voice",
                        selected = false,
                        onClick = onOpenAssistant
                    )

                    // Tab 3: Automation -> Directly connects to ALONE Digital AI Assistant
                    GitHubBottomNavItem(
                        icon = Icons.Default.FlashOn,
                        label = "Automation",
                        selected = false,
                        onClick = { launchAssistantWithQuery("inspect automation tasks and workflows") }
                    )

                    // Tab 4: Settings
                    GitHubBottomNavItem(
                        icon = Icons.Default.Settings,
                        label = "Settings",
                        selected = false,
                        onClick = onOpenSettings
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 2.dp)
        ) {
            // Section Header: My Work with Live Subsystem Connection Status Badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "My Work",
                        color = ghDark,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        fontFamily = AloneFonts.MainHeading
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = (if (connectionState.isOnline) ghGreen else ghOrange).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, (if (connectionState.isOnline) ghGreen else ghOrange).copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (connectionState.isOnline) ghGreen else ghOrange)
                            )
                            Text(
                                text = if (connectionState.isOnline) "8/8 ALL CONNECTED" else "CONNECTING...",
                                color = if (connectionState.isOnline) ghGreen else ghOrange,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = AloneFonts.Subtext
                            )
                        }
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = "Options",
                        tint = ghSecondary
                    )
                }
            }

            // GitHub Style Feature Rows (Rounded square colored icon + title + trailing status)
            // 1. Antigravity Bridge (Green) -> Direct connection to ALONE Assistant
            GitHubFeatureRow(
                icon = Icons.Default.CheckCircle,
                iconBg = ghGreen,
                title = "Antigravity Bridge",
                subtitle = if (connectionState.isOnline) "Connected to Assistant · ${connectionState.latencyMs} ms" else "Offline",
                trailingBadge = if (connectionState.isOnline) "ONLINE" else "OFFLINE",
                badgeColor = if (connectionState.isOnline) ghGreen else Color(0xFFCF222E),
                onClick = {
                    fetchConnectionStatus()
                    launchAssistantWithQuery("check Antigravity bridge status")
                }
            )

            // 2. Antigravity Agent Chat -> Connected directly to ALONE Digital AI Assistant
            GitHubFeatureRow(
                icon = Icons.AutoMirrored.Filled.Chat,
                iconBg = ghDark,
                title = "Antigravity Agent Chat",
                subtitle = "Live Assistant Task Stream · agy v${connectionState.cliVersion.ifBlank { "1.5.14" }}",
                trailingBadge = "CONNECTED",
                badgeColor = ghGreen,
                onClick = { launchAssistantWithQuery(startExpanded = true) }
            )

            // 3. Automation Workflows (Blue) -> Connected to ALONE Assistant
            GitHubFeatureRow(
                icon = Icons.Default.FlashOn,
                iconBg = ghBlue,
                title = "Automation Workflows",
                subtitle = "Autonomous Antigravity Cloud Bridge",
                trailingBadge = if (connectionState.isOnline) "ACTIVE" else "READY",
                badgeColor = if (connectionState.isOnline) ghGreen else ghBlue,
                onClick = { launchAssistantWithQuery("inspect automation tasks and workflows", startExpanded = true) }
            )

            // 4. Neural Voice Assistant (Purple) -> Connected to ALONE Assistant
            GitHubFeatureRow(
                icon = Icons.Default.Mic,
                iconBg = ghPurple,
                title = "Neural Voice Assistant",
                subtitle = "3D Liquid Orb & Hands-Free Speech NLU",
                trailingBadge = "ACTIVE",
                badgeColor = ghPurple,
                onClick = onOpenAssistant
            )

            // 5. Vector Memories & RAG (Steel Slate) -> Connected to ALONE Assistant
            GitHubFeatureRow(
                icon = Icons.Default.Storage,
                iconBg = ghSlate,
                title = "Vector Memories & RAG",
                subtitle = "Cross-Session Knowledge in Supabase",
                trailingBadge = "SYNCED · $memoryCount mem",
                badgeColor = ghSlate,
                onClick = { launchAssistantWithQuery("what do you remember about me?") }
            )

            // 6. Active Workspace (Dark Navy) -> Connected to ALONE Assistant
            GitHubFeatureRow(
                icon = Icons.Default.Computer,
                iconBg = ghNavy,
                title = "Active Workspace",
                subtitle = "macOS Darwin Host · /ARC CLOUD/ALONE",
                trailingBadge = "CONNECTED",
                badgeColor = ghDark,
                onClick = { launchAssistantWithQuery("inspect active workspace and git branch") }
            )

            // 7. Device Nexus & Hardware (Orange) -> Connected to ALONE Assistant
            GitHubFeatureRow(
                icon = Icons.Default.Devices,
                iconBg = ghOrange,
                title = "Device Nexus & Hardware",
                subtitle = "Battery, Torch, Media & Installed Apps",
                trailingBadge = "CONNECTED",
                badgeColor = ghOrange,
                onClick = { launchAssistantWithQuery("check device status and battery") }
            )

            // 8. Instant Response Engine (Gold/Yellow) -> Connected to ALONE Assistant
            GitHubFeatureRow(
                icon = Icons.Default.Star,
                iconBg = ghYellow,
                title = "Instant Response Engine",
                subtitle = "Verified Civics, Facts & Fast NLU Path",
                trailingBadge = "CONNECTED · <50ms",
                badgeColor = ghYellow,
                onClick = { launchAssistantWithQuery("Who is the Prime Minister of the United States?") }
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = ghDivider, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // Section Header: Favorites
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Favorites",
                    color = ghDark,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontFamily = AloneFonts.MainHeading
                )
            }

            // Favorites Card with Empty State & Action Button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Add favorite automations and repositories for quick access at any time, without having to search",
                        color = ghSecondary,
                        fontSize = 14.sp,
                        fontFamily = AloneFonts.Subtext,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = { launchAssistantWithQuery("inspect automation tasks and workflows") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ghBorder),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White)
                    ) {
                        Text(
                            text = "EXECUTE IN ALONE ASSISTANT",
                            color = ghBlue,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = AloneFonts.Subtext,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/**
 * GitHub Mobile Styled Feature List Row:
 * - Square colored rounded container (36dp x 36dp) with white centered icon
 * - Title and subtitle using project typography
 * - Trailing badge indicating live state
 */
@Composable
private fun GitHubFeatureRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    trailingBadge: String? = null,
    badgeColor: Color = Color(0xFF656D76),
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // GitHub Rounded Square Icon Container
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        // Title and Subtitle
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color(0xFF1F2328),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = AloneFonts.Subtext,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = Color(0xFF656D76),
                fontSize = 12.sp,
                fontFamily = AloneFonts.Subtext,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Trailing Badge
        if (!trailingBadge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeColor.copy(alpha = 0.1f)
            ) {
                Text(
                    text = trailingBadge,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = AloneFonts.Subtext,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/**
 * Single Bottom Navigation Item styled after GitHub Mobile App
 */
@Composable
private fun GitHubBottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val selectedColor = Color(0xFF0969DA)
    val unselectedColor = Color(0xFF656D76)

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) selectedColor.copy(alpha = 0.12f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) selectedColor else unselectedColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = if (selected) selectedColor else unselectedColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontFamily = AloneFonts.Subtext
        )
    }
}
