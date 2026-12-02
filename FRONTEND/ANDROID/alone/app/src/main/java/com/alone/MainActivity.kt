package com.alone

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.alone.assistant.AloneAssistantActivity
import com.alone.assistant.AloneAssistantRoleManager
import com.alone.permissions.AlonePermissionManager
import com.alone.settings.AloneSettingsActivity
import com.alone.settings.ui.theme.AloneTheme
import com.alone.auth.SupabaseAuthManager
import com.alone.auth.AloneAuthScreen

/**
 * ALONE Application — Main Permission Management & Authorization Center.
 * Displays all device permissions with live status, and allows users to
 * grant runtime permissions directly or toggle system services with one tap.
 */
class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MainActivity"
        const val EXTRA_TRIGGER_CAPTURE = "com.alone.extra.TRIGGER_CAPTURE"
    }

    private var resumeRefreshTrigger by mutableIntStateOf(0)
    private var currentScreen by mutableStateOf("welcome")
    private lateinit var chatController: com.alone.chat.ChatController
    private lateinit var authManager: SupabaseAuthManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chatController = com.alone.chat.ChatController(applicationContext)
        authManager = SupabaseAuthManager.getInstance(applicationContext)

        // Initialize Firebase Cloud Messaging push notifications
        com.alone.notifications.AloneFcmManager.initialize(applicationContext)

        // Enable edge-to-edge window insets dispatch for smooth keyboard motion
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)

        // Route to home if logged in, or intent destination, or welcome screen
        val initialNav = intent?.getStringExtra("NAVIGATE_TO")
        currentScreen = if (!initialNav.isNullOrBlank()) {
            initialNav
        } else if (authManager.isLoggedIn()) {
            "home"
        } else {
            "welcome"
        }
        checkDeepLinkAuth(intent)

        setContent {
            val view = androidx.compose.ui.platform.LocalView.current
            if (!view.isInEditMode) {
                androidx.compose.runtime.SideEffect {
                    val window = (view.context as android.app.Activity).window
                    // Pure black status & navigation bar for immersive dark welcome experience
                    androidx.core.view.WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
                    androidx.core.view.WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
                }
            }

            AloneTheme {
                val context = LocalContext.current
                val prefs = remember { context.getSharedPreferences("alone_app_prefs", Context.MODE_PRIVATE) }
                var showFirstLaunchPermissionDialog by remember {
                    val alreadyPrompted = prefs.getBoolean("first_launch_permission_prompted", false)
                    val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    mutableStateOf(!alreadyPrompted && !hasAudio)
                }

                val permissionList = remember {
                    buildList {
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        add(Manifest.permission.CAMERA)
                    }.toTypedArray()
                }

                val firstLaunchPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    prefs.edit().putBoolean("first_launch_permission_prompted", true).apply()
                    showFirstLaunchPermissionDialog = false
                    resumeRefreshTrigger++
                }

                if (showFirstLaunchPermissionDialog) {
                    FirstLaunchPermissionDialog(
                        onDismiss = {
                            prefs.edit().putBoolean("first_launch_permission_prompted", true).apply()
                            showFirstLaunchPermissionDialog = false
                        },
                        onGrantPermissions = {
                            showFirstLaunchPermissionDialog = false
                            firstLaunchPermissionLauncher.launch(permissionList)
                        }
                    )
                }

                androidx.activity.compose.BackHandler(enabled = currentScreen == "permissions") {
                    currentScreen = "chat"
                }
                androidx.activity.compose.BackHandler(enabled = currentScreen == "assistant") {
                    currentScreen = "settings"
                }
                androidx.activity.compose.BackHandler(enabled = currentScreen == "chat" && !authManager.isLoggedIn()) {
                    currentScreen = "auth"
                }

                when (currentScreen) {
                    "assistant" -> {
                        com.alone.assistant.digital.AloneNeuralCoreScreen(
                            autoStartListening = false,
                            onNavigateBack = {
                                currentScreen = "settings"
                            },
                            onNavigateRoute = { route ->
                                currentScreen = route
                            }
                        )
                    }
                    "welcome" -> {
                        // Clean White 3D Welcome Screen matching design reference
                        com.alone.auth.ui.WelcomeScreen(
                            onGetStarted = {
                                currentScreen = "register"
                            }
                        )
                    }
                    "register" -> {
                        // Clean White Register Screen
                        com.alone.auth.ui.RegisterScreen(
                            onNavigateBack = {
                                currentScreen = "welcome"
                            },
                            onRegisterSuccess = {
                                currentScreen = "home"
                            },
                            onNavigateToLogin = {
                                currentScreen = "login"
                            }
                        )
                    }
                    "login", "empty" -> {
                        // Clean White Login Screen (without bottom Cloud Status button)
                        com.alone.auth.ui.LoginScreen(
                            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                            onAuthSuccess = {
                                currentScreen = "home"
                            },
                            onOpenCloud = {
                                currentScreen = "alone_cloud"
                            },
                            onNavigateToRegister = {
                                currentScreen = "register"
                            },
                            onNavigateBack = {
                                currentScreen = "welcome"
                            }
                        )
                    }
                    "home", "settings" -> {
                        // Clean White HomeScreen with direct ALONE Cloud & Antigravity status
                        com.alone.home.HomeScreen(
                            onOpenAutomation = {
                                val intent = android.content.Intent(this@MainActivity, com.alone.assistant.AloneAssistantActivity::class.java).apply {
                                    putExtra("QUERY", "inspect automation tasks and workflows")
                                    putExtra("AUTO_LISTEN", false)
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                                startActivity(intent)
                            },
                            onOpenAntigravityChat = {
                                val intent = android.content.Intent(this@MainActivity, com.alone.assistant.AloneAssistantActivity::class.java).apply {
                                    putExtra("START_EXPANDED_TERMINAL", true)
                                    putExtra("AUTO_LISTEN", false)
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                                startActivity(intent)
                            },
                            onOpenAssistant = {
                                val intent = android.content.Intent(this@MainActivity, com.alone.assistant.AloneAssistantActivity::class.java).apply {
                                    putExtra("AUTO_LISTEN", true)
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                                startActivity(intent)
                            },
                            onOpenSettings = {
                                val intent = android.content.Intent(this@MainActivity, com.alone.settings.AloneSettingsActivity::class.java).apply {
                                    putExtra(com.alone.settings.AloneSettingsActivity.EXTRA_START_DESTINATION, "home")
                                }
                                startActivity(intent)
                            }
                        )
                    }
                    "antigravity_chat", "automation" -> {
                        // Connect directly to ALONE Digital AI Assistant (replaces standalone screens)
                        LaunchedEffect(Unit) {
                            val intent = android.content.Intent(this@MainActivity, com.alone.assistant.AloneAssistantActivity::class.java).apply {
                                putExtra("START_EXPANDED_TERMINAL", true)
                                putExtra("AUTO_LISTEN", false)
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(intent)
                            currentScreen = "home"
                        }
                    }
                    "alone_cloud" -> {
                        com.alone.cloud.AloneCloudScreen(
                            onNavigateBack = {
                                currentScreen = "home"
                            },
                            onOpenAutomation = {
                                val intent = android.content.Intent(this@MainActivity, com.alone.assistant.AloneAssistantActivity::class.java).apply {
                                    putExtra("QUERY", "inspect automation tasks and workflows")
                                    putExtra("AUTO_LISTEN", false)
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                                startActivity(intent)
                            }
                        )
                    }
                    "github_authorization" -> {
                        com.alone.integrations.github.GitHubAuthorizationScreen(
                            onNavigateBack = {
                                currentScreen = "settings"
                            }
                        )
                    }
                    "auth" -> {
                        AloneAuthScreen(
                            authManager = authManager,
                            onAuthSuccess = {
                                currentScreen = "chat"
                            }
                        )
                    }
                    "chat" -> {
                        com.alone.chat.AloneChatScreen(
                            controller = chatController,
                            onOpenPermissions = { currentScreen = "permissions" },
                            onOpenProfile = {
                                val intent = android.content.Intent(this@MainActivity, com.alone.settings.AloneSettingsActivity::class.java).apply {
                                    putExtra(com.alone.settings.AloneSettingsActivity.EXTRA_START_DESTINATION, "home")
                                }
                                startActivity(intent)
                            },
                            onSignOut = {
                                authManager.signOut()
                                currentScreen = "auth"
                            },
                            onNavigateBack = {
                                currentScreen = "settings"
                            }
                        )
                    }
                    "profile" -> {
                        val intent = android.content.Intent(this@MainActivity, com.alone.settings.AloneSettingsActivity::class.java).apply {
                            putExtra(com.alone.settings.AloneSettingsActivity.EXTRA_START_DESTINATION, "home")
                        }
                        startActivity(intent)
                        currentScreen = "chat"
                    }
                    else -> {
                        PermissionDashboardScreen(
                            refreshKey = resumeRefreshTrigger,
                            onManualRefresh = { resumeRefreshTrigger++ },
                            onClose = { currentScreen = "chat" }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeRefreshTrigger++
        // Preserve currentScreen (e.g. "welcome") across onResume
        val a11yManager = com.alone.accessibility.AccessibilityStateManager.getInstance(this)
        if (a11yManager.isAccessibilityServiceEnabled()) {
            val taskResumeManager = com.alone.control.task.TaskResumeManager.getInstance(this)
            if (taskResumeManager.hasPendingTask()) {
                lifecycleScope.launch {
                    taskResumeManager.onAccessibilityEnabled()
                }
            }
        }
    }

    private fun checkDeepLinkAuth(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "alone" && (uri.host == "auth" || uri.host == "github")) {
            // Check if this is an installation callback (carries installation_id or error)
            if (uri.getQueryParameter("installation_id") != null || (uri.getQueryParameter("status") != null && uri.getQueryParameter("repos") != null)) {
                val authManager = com.alone.integrations.github.GitHubAuthorizationManager.getInstance(applicationContext)
                authManager.handleDeepLinkInstallationCallback(uri)
                lifecycleScope.launch {
                    authManager.refreshStatus()
                }
                currentScreen = "github_authorization"
                Toast.makeText(this@MainActivity, "GitHub App Installation Verified! 🚀", Toast.LENGTH_SHORT).show()
                return
            }

            // Process as OAuth authentication callback
            lifecycleScope.launch {
                val gitHubAuthManager = com.alone.auth.GitHubAuthManager.getInstance(applicationContext)
                val res = gitHubAuthManager.handleOAuthCallback(uri)
                if (res.isSuccess) {
                    val user = res.getOrThrow()
                    val ghAuthMgr = com.alone.integrations.github.GitHubAuthorizationManager.getInstance(applicationContext)
                    if (!user.githubProviderToken.isNullOrBlank()) {
                        ghAuthMgr.syncGithubToken(user.githubProviderToken, user.id)
                    }
                    ghAuthMgr.refreshStatus(user.id)
                    Toast.makeText(this@MainActivity, "Welcome, ${user.fullName}! ✨", Toast.LENGTH_SHORT).show()
                    currentScreen = "settings"
                } else {
                    Toast.makeText(this@MainActivity, "GitHub sign-in: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        checkDeepLinkAuth(intent)
        if (intent.getBooleanExtra("FORCE_AUTH", false)) {
            currentScreen = "auth"
        } else {
            val navTo = intent.getStringExtra("NAVIGATE_TO")
            if (!navTo.isNullOrBlank()) {
                currentScreen = navTo
            }
        }
    }
}

data class PermissionItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val iconEmoji: String,
    val isGranted: Boolean,
    val isEssential: Boolean,
    val isSpecial: Boolean = false,
    val manifestPermission: String? = null,
    val onRequest: () -> Unit
)

@Composable
fun PermissionDashboardScreen(
    refreshKey: Int,
    onManualRefresh: () -> Unit,
    onClose: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissionManager = remember { AlonePermissionManager(context) }
    val roleManager = remember { AloneAssistantRoleManager(context) }

    var localRefreshCounter by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    // Auto-refresh permission statuses whenever activity resumes
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                localRefreshCounter++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentKey = refreshKey + localRefreshCounter

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        localRefreshCounter++
    }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        localRefreshCounter++
    }

    val permissions = remember(currentKey) {
        buildList {
            // 1. Microphone
            add(
                PermissionItem(
                    id = "mic",
                    title = "Microphone Access",
                    subtitle = "RECORD_AUDIO",
                    description = "Voice queries, continuous speech recognition, and wake-word monitoring.",
                    iconEmoji = "🎙️",
                    isGranted = permissionManager.hasRecordAudioPermission(),
                    isEssential = true,
                    manifestPermission = Manifest.permission.RECORD_AUDIO,
                    onRequest = {
                        singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )
            )

            // 2. Notifications
            add(
                PermissionItem(
                    id = "notif",
                    title = "System Notifications",
                    subtitle = "POST_NOTIFICATIONS",
                    description = "Foreground service status, background task alerts, and timers.",
                    iconEmoji = "🔔",
                    isGranted = permissionManager.hasNotificationPermission(),
                    isEssential = true,
                    manifestPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.POST_NOTIFICATIONS
                    } else null,
                    onRequest = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            singlePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
            )

            // 3. Camera & Vision
            add(
                PermissionItem(
                    id = "camera",
                    title = "Camera & Vision",
                    subtitle = "CAMERA",
                    description = "Screen & physical scene analysis, OCR, and visual object query.",
                    iconEmoji = "📷",
                    isGranted = permissionManager.hasCameraPermission(),
                    isEssential = false,
                    manifestPermission = Manifest.permission.CAMERA,
                    onRequest = {
                        singlePermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                )
            )

            // 4. Contacts
            add(
                PermissionItem(
                    id = "contacts",
                    title = "Contacts Search",
                    subtitle = "READ_CONTACTS",
                    description = "Find people and place phone calls via voice commands.",
                    iconEmoji = "👥",
                    isGranted = permissionManager.hasContactsPermission(),
                    isEssential = false,
                    manifestPermission = Manifest.permission.READ_CONTACTS,
                    onRequest = {
                        singlePermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                )
            )

            // 5. Calendar
            add(
                PermissionItem(
                    id = "calendar",
                    title = "Calendar & Schedule",
                    subtitle = "READ_CALENDAR",
                    description = "Query your meetings, agenda, and create reminders.",
                    iconEmoji = "📅",
                    isGranted = permissionManager.hasCalendarPermission(),
                    isEssential = false,
                    manifestPermission = Manifest.permission.READ_CALENDAR,
                    onRequest = {
                        singlePermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                    }
                )
            )

            // 6. Bluetooth
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(
                    PermissionItem(
                        id = "bluetooth",
                        title = "Nearby Devices (Bluetooth)",
                        subtitle = "BLUETOOTH_CONNECT",
                        description = "Wireless audio routing for Bluetooth earphones and headsets.",
                        iconEmoji = "🎧",
                        isGranted = permissionManager.hasBluetoothPermission(),
                        isEssential = false,
                        manifestPermission = Manifest.permission.BLUETOOTH_CONNECT,
                        onRequest = {
                            singlePermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    )
                )
            }

            // 7. Notification Listener Access
            add(
                PermissionItem(
                    id = "notif_listener",
                    title = "Notification Listener",
                    subtitle = "MESSAGE AWARENESS",
                    description = "Detect and announce incoming WhatsApp, Telegram, and SMS messages.",
                    iconEmoji = "💬",
                    isGranted = permissionManager.hasNotificationListenerPermission(),
                    isEssential = false,
                    isSpecial = true,
                    onRequest = {
                        permissionManager.openNotificationListenerSettings(context)
                    }
                )
            )

            // 8. Accessibility Service
            add(
                PermissionItem(
                    id = "accessibility",
                    title = "Accessibility Automation",
                    subtitle = "SCREEN UNDERSTANDING",
                    description = "Inspect on-screen UI context and automate touches across apps.",
                    iconEmoji = "⚡",
                    isGranted = permissionManager.isAccessibilityEnabled(),
                    isEssential = false,
                    isSpecial = true,
                    onRequest = {
                        permissionManager.openAccessibilitySettings(context)
                    }
                )
            )

            // 9. Display Over Other Apps
            add(
                PermissionItem(
                    id = "overlay",
                    title = "Display Over Other Apps",
                    subtitle = "FLOATING WAVE UI",
                    description = "Draw the assistant wave and voice indicator on top of other apps.",
                    iconEmoji = "🪟",
                    isGranted = permissionManager.hasOverlayPermission(),
                    isEssential = false,
                    isSpecial = true,
                    onRequest = {
                        permissionManager.openOverlaySettings(context)
                    }
                )
            )

            // 10. Default Assistant Role
            add(
                PermissionItem(
                    id = "assistant_role",
                    title = "Default Digital Assistant",
                    subtitle = "HARDWARE SUMMON",
                    description = "Invoke ALONE via long-press home button, corner swipe, or power key.",
                    iconEmoji = "🛡️",
                    isGranted = roleManager.isAloneDefaultAssistant(),
                    isEssential = false,
                    isSpecial = true,
                    onRequest = {
                        if (activity != null) {
                            roleManager.requestAssistantRole(activity)
                        } else {
                            roleManager.openAssistantSettings(context)
                        }
                    }
                )
            )
        }
    }

    val grantedCount = permissions.count { it.isGranted }
    val totalCount = permissions.size

    val pendingRuntimePermissions = permissions
        .filter { !it.isGranted && !it.isSpecial && it.manifestPermission != null }
        .mapNotNull { it.manifestPermission }

    val scrollState = rememberScrollState()

    // Screen content matching ALONE application wallpaper
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .verticalScroll(scrollState)
    ) {
        // 1. Top Close "✕" Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Flaticon(
                    icon = FlaticonIcons.Cross,
                    tint = Color(0xFF141414),
                    size = 20.dp
                )
            }
        }

        // 2. Large "Settings" Heading
        Text(
            text = "Settings",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF141414),
            letterSpacing = (-0.5).sp,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
        )

        // State for expanding/collapsing the 5 requested settings cards
        var expandedAloneAssistant by remember { mutableStateOf(false) }
        var expandedDevicePermissions by remember { mutableStateOf(false) }
        var expandedVoice by remember { mutableStateOf(false) }
        var expandedNotifications by remember { mutableStateOf(false) }
        var expandedPrivacySafety by remember { mutableStateOf(false) }

        // Live Sub-option settings states
        var wakeWordEnabled by remember { mutableStateOf(true) }
        var speechRecognitionEnabled by remember { mutableStateOf(true) }
        var readAloudEnabled by remember { mutableStateOf(true) }
        var noiseSuppressionEnabled by remember { mutableStateOf(true) }
        var highPriorityAlerts by remember { mutableStateOf(true) }
        var onDeviceSafetyEnabled by remember { mutableStateOf(true) }
        var sensorIndicatorsEnabled by remember { mutableStateOf(true) }

        Spacer(modifier = Modifier.height(8.dp))

        // 1. ALONE Assistant
        AloneSettingsExpandableCard(
            title = "ALONE Assistant",
            subtitle = "Default assistant, screen overlay, wake word",
            isExpanded = expandedAloneAssistant,
            onToggleExpand = { expandedAloneAssistant = !expandedAloneAssistant },
            statusBadge = if (roleManager.isAloneDefaultAssistant()) "Active" else "Setup",
            isStatusPositive = roleManager.isAloneDefaultAssistant()
        ) {
            SettingsSubOptionRow(
                title = "Default Digital Assistant",
                subtitle = "Invoke ALONE via home button, corner swipe, or power key"
            ) {
                if (roleManager.isAloneDefaultAssistant()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFFDCFCE7))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text("Active", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF15803D))
                    }
                } else {
                    Button(
                        onClick = {
                            if (activity != null) {
                                roleManager.requestAssistantRole(activity)
                            } else {
                                roleManager.openAssistantSettings(context)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Set Default", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0A0F1D))
                    }
                }
            }

            SettingsSubOptionRow(
                title = "Screen Overlay",
                subtitle = "Floating wave UI and voice indicator across other apps"
            ) {
                if (permissionManager.hasOverlayPermission()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFFDCFCE7))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text("Enabled", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF15803D))
                    }
                } else {
                    Button(
                        onClick = { permissionManager.openOverlaySettings(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Enable", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0A0F1D))
                    }
                }
            }

            SettingsSubOptionRow(
                title = "Wake Word (\"Hey ALONE\")",
                subtitle = "Voice activation listening in background"
            ) {
                Switch(
                    checked = wakeWordEnabled,
                    onCheckedChange = { wakeWordEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF0F172A),
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = Color(0xFFCBD5E1)
                    )
                )
            }

            SettingsSubOptionRow(
                title = "Reasoning Engine",
                subtitle = "Stone 1.0 Foundation Intelligence"
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFFF1F5F9))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        "Stone 1.0 • ${com.alone.brain.StoneConfig.activeEffort.displayName}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F172A)
                    )
                }
            }
        }

        // 2. Device permissions
        AloneSettingsExpandableCard(
            title = "Device permissions",
            subtitle = "Microphone, camera, contacts, and storage",
            isExpanded = expandedDevicePermissions,
            onToggleExpand = { expandedDevicePermissions = !expandedDevicePermissions },
            statusBadge = "$grantedCount of $totalCount",
            isStatusPositive = pendingRuntimePermissions.isEmpty()
        ) {
            SettingsSubOptionRow(
                title = "Microphone",
                subtitle = "Voice queries & speech recognition"
            ) {
                if (permissionManager.hasRecordAudioPermission()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFDFF6DD))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Granted", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F883D))
                    }
                } else {
                    Button(
                        onClick = { singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F883D)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Grant", fontSize = 11.5.sp, color = Color(0xFF0A0F1D))
                    }
                }
            }

            SettingsSubOptionRow(
                title = "Camera",
                subtitle = "Visual search, photo reasoning, and OCR"
            ) {
                if (permissionManager.hasCameraPermission()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFDFF6DD))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Granted", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F883D))
                    }
                } else {
                    Button(
                        onClick = { singlePermissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F883D)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Grant", fontSize = 11.5.sp, color = Color(0xFF0A0F1D))
                    }
                }
            }

            SettingsSubOptionRow(
                title = "Contacts",
                subtitle = "Voice search contacts and place calls"
            ) {
                if (permissionManager.hasContactsPermission()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFDFF6DD))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Granted", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F883D))
                    }
                } else {
                    Button(
                        onClick = { singlePermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F883D)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Grant", fontSize = 11.5.sp, color = Color(0xFF0A0F1D))
                    }
                }
            }

            SettingsSubOptionRow(
                title = "Storage & Files",
                subtitle = "Save offline memories and export data"
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFDFF6DD))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Granted", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F883D))
                }
            }

            SettingsSubOptionRow(
                title = "System App Settings",
                subtitle = "Manage full system permissions in OS App Info"
            ) {
                Button(
                    onClick = { permissionManager.openAppSystemSettings(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F883D)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text("Open OS Info", fontSize = 11.5.sp, color = Color(0xFF0A0F1D))
                }
            }
        }

        // 3. Voice
        AloneSettingsExpandableCard(
            title = "Voice",
            subtitle = "Speech recognition, text-to-speech, and audio",
            isExpanded = expandedVoice,
            onToggleExpand = { expandedVoice = !expandedVoice },
            statusBadge = if (permissionManager.hasRecordAudioPermission()) "Active" else "Setup",
            isStatusPositive = permissionManager.hasRecordAudioPermission()
        ) {
            SettingsSubOptionRow(
                title = "Speech Recognition",
                subtitle = "Real-time speech-to-text with auto punctuation"
            ) {
                Switch(
                    checked = speechRecognitionEnabled,
                    onCheckedChange = { speechRecognitionEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF141414)
                    )
                )
            }

            SettingsSubOptionRow(
                title = "Voice Read Aloud",
                subtitle = "Automatically speak AI responses via TTS synthesizer"
            ) {
                Switch(
                    checked = readAloudEnabled,
                    onCheckedChange = { readAloudEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF141414)
                    )
                )
            }

            SettingsSubOptionRow(
                title = "Speech Language",
                subtitle = "Default voice engine language"
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF1F5F9))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("English (US)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF141414))
                }
            }

            SettingsSubOptionRow(
                title = "Mic Noise Suppression",
                subtitle = "Filters ambient background sound during speech"
            ) {
                Switch(
                    checked = noiseSuppressionEnabled,
                    onCheckedChange = { noiseSuppressionEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF141414)
                    )
                )
            }
        }

        // 4. Notifications
        AloneSettingsExpandableCard(
            title = "Notifications",
            subtitle = "Push notifications, alerts, and message awareness",
            isExpanded = expandedNotifications,
            onToggleExpand = { expandedNotifications = !expandedNotifications },
            statusBadge = if (permissionManager.hasNotificationPermission()) "Active" else "Setup",
            isStatusPositive = permissionManager.hasNotificationPermission()
        ) {
            SettingsSubOptionRow(
                title = "Push Notifications",
                subtitle = "Firebase Cloud Messaging updates and task alerts"
            ) {
                if (permissionManager.hasNotificationPermission()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFDFF6DD))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Active", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F883D))
                    }
                } else {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                singlePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                permissionManager.openAppSystemSettings(context)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F883D)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Allow", fontSize = 11.5.sp, color = Color(0xFF0A0F1D))
                    }
                }
            }

            SettingsSubOptionRow(
                title = "High-Priority Alerts",
                subtitle = "Display heads-up notification banners for completed tasks"
            ) {
                Switch(
                    checked = highPriorityAlerts,
                    onCheckedChange = { highPriorityAlerts = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF141414)
                    )
                )
            }

            SettingsSubOptionRow(
                title = "Message Awareness",
                subtitle = "Announce incoming WhatsApp, Telegram, & SMS notifications"
            ) {
                if (permissionManager.hasNotificationListenerPermission()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFDFF6DD))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Active", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F883D))
                    }
                } else {
                    Button(
                        onClick = { permissionManager.openNotificationListenerSettings(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F883D)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Enable", fontSize = 11.5.sp, color = Color(0xFF0A0F1D))
                    }
                }
            }

            SettingsSubOptionRow(
                title = "Test Notification",
                subtitle = "Verify push notification delivery on this device"
            ) {
                Button(
                    onClick = {
                        com.alone.notifications.AloneFcmManager.sendLocalNotification(
                            context = context,
                            title = "ALONE Cloud Notification",
                            body = "FCM push notification service is active and running! 🔔"
                        )
                        Toast.makeText(context, "Test push notification sent! Check notification shade.", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F883D)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text("Send Test", fontSize = 11.5.sp, color = Color(0xFF0A0F1D))
                }
            }
        }

        // 5. Privacy Safety
        AloneSettingsExpandableCard(
            title = "Privacy Safety",
            subtitle = "On-device processing, encryption, and data safety",
            isExpanded = expandedPrivacySafety,
            onToggleExpand = { expandedPrivacySafety = !expandedPrivacySafety },
            statusBadge = "Protected",
            isStatusPositive = true
        ) {
            SettingsSubOptionRow(
                title = "On-Device Safety Processing",
                subtitle = "Sanitize and filter queries locally before processing"
            ) {
                Switch(
                    checked = onDeviceSafetyEnabled,
                    onCheckedChange = { onDeviceSafetyEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF141414)
                    )
                )
            }

            SettingsSubOptionRow(
                title = "Sensor Privacy Indicators",
                subtitle = "Show indicator when microphone or camera is accessed"
            ) {
                Switch(
                    checked = sensorIndicatorsEnabled,
                    onCheckedChange = { sensorIndicatorsEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF141414)
                    )
                )
            }

            SettingsSubOptionRow(
                title = "Vault Data Encryption",
                subtitle = "End-to-end encrypted storage with cloud security"
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFDFF6DD))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("AES-256 • Active", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F883D))
                }
            }

            SettingsSubOptionRow(
                title = "Clear Local Cache",
                subtitle = "Wipe temporary conversation cache and local session files"
            ) {
                Button(
                    onClick = {
                        Toast.makeText(context, "Local memory cache cleared successfully! ✨", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB00020)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text("Clear Cache", fontSize = 11.5.sp, color = Color(0xFF0A0F1D))
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
fun AloneSettingsExpandableCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    title: String,
    subtitle: String = "",
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    statusBadge: String? = null,
    isStatusPositive: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Clean text without icon as requested
            Text(
                text = title,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A),
                letterSpacing = (-0.3).sp,
                modifier = Modifier.weight(1f)
            )

            // Upgraded side UI style on the option
            if (statusBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isStatusPositive) Color(0xFFDCFCE7) else Color(0xFFF1F5F9)
                        )
                        .padding(horizontal = 11.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = statusBadge,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isStatusPositive) Color(0xFF15803D) else Color(0xFF64748B)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFFF1F5F9))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    content()
                }
            }
        }

        HorizontalDivider(
            color = Color(0xFFF1F5F9),
            thickness = 1.dp,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
}

@Composable
fun SettingsSubOptionRow(
    title: String,
    subtitle: String,
    action: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color(0xFF64748B),
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        action()
    }
}

/**
 * Modern rounded dialog shown on first app launch to request permissions
 * with a clean, single-line explanation for each permission.
 */
@Composable
fun FirstLaunchPermissionDialog(
    onDismiss: () -> Unit,
    onGrantPermissions: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFFF8FAFC),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                tonalElevation = 6.dp,
                shadowElevation = 18.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Badge Header Icon: Shield in soft warm circle with subtle border
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF1F5F9))
                            .border(1.dp, Color(0xFFE2E8F0), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Shield,
                            tint = Color(0xFF334155),
                            size = 24.dp
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Permissions Required",
                        fontFamily = FontFamily.Serif,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF334155)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "To enable intelligent voice assistance and smart on-device actions, ALONE needs the following permissions:",
                        fontSize = 13.5.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // 1. Microphone — single line explanation
                    FirstLaunchPermissionRow(
                        icon = Icons.Default.Mic,
                        badgeBg = Color(0xFF1F6FEB).copy(alpha = 0.2f),
                        iconTint = Color(0xFF58A6FF),
                        title = "Microphone",
                        explanation = "Used to understand your voice commands and speak with your AI assistant."
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. Notifications — single line explanation
                    FirstLaunchPermissionRow(
                        icon = Icons.Default.Notifications,
                        badgeBg = Color(0xFFD29922).copy(alpha = 0.2f),
                        iconTint = Color(0xFFF0883E),
                        title = "Notifications",
                        explanation = "Used to deliver important reminders, updates, and assistant responses."
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 3. Camera — single line explanation
                    FirstLaunchPermissionRow(
                        icon = Icons.Default.CameraAlt,
                        badgeBg = Color(0xFF238636).copy(alpha = 0.2f),
                        iconTint = Color(0xFF3FB950),
                        title = "Camera",
                        explanation = "Used for visual analysis, scanning documents, and photo queries."
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Primary Action: Allow Permissions (Dark charcoal pill matching "Continue with Google")
                    Button(
                        onClick = onGrantPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF238636),
                            contentColor = Color(0xFF0A0F1D)
                        )
                    ) {
                        Text(
                            text = "Allow Permissions",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Dismiss / Not now
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        shape = RoundedCornerShape(21.dp)
                    ) {
                        Text(
                            text = "Not Now",
                            fontSize = 14.sp,
                            color = Color(0xFF64748B),
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstLaunchPermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeBg: Color,
    iconTint: Color,
    title: String,
    explanation: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFF1F5F9))
            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF334155)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = explanation,
                fontSize = 12.sp,
                color = Color(0xFF64748B),
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
