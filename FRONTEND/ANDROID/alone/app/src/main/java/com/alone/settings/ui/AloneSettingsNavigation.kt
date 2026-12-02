package com.alone.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.screens.*

@Composable
fun AloneSettingsNavigation(
    viewModel: AloneSettingsViewModel,
    startDestination: String = "home",
    navController: NavHostController = rememberNavController()
) {
    androidx.compose.runtime.LaunchedEffect(startDestination) {
        if (startDestination.isNotBlank() && startDestination != "home") {
            navController.navigate(startDestination) {
                launchSingleTop = true
            }
        }
    }

    val handleBack: () -> Unit = {
        val popped = navController.popBackStack()
        if (!popped) {
            navController.navigate("home") {
                popUpTo("home") { inclusive = false }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = "home"
    ) {
        composable("home") {
            AloneSettingsHomeScreen(
                viewModel = viewModel,
                onNavigate = { route -> navController.navigate(route) }
            )
        }
        composable("profile") {
            val context = androidx.compose.ui.platform.LocalContext.current
            val authManager = androidx.compose.runtime.remember { com.alone.auth.SupabaseAuthManager.getInstance(context.applicationContext) }
            val conversationManager = androidx.compose.runtime.remember { com.alone.chat.ChatController(context.applicationContext).conversationManager }
            com.alone.auth.AloneProfileScreen(
                authManager = authManager,
                conversationManager = conversationManager,
                onBack = handleBack,
                onSignOut = {
                    authManager.signOut()
                    val activity = context as? android.app.Activity
                    activity?.finish()
                }
            )
        }
        composable("billing") {
            BillingSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("capabilities") {
            CapabilitiesSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("onboarding") {
            AloneOnboardingScreen(
                viewModel = viewModel,
                onFinishOnboarding = {
                    navController.navigate("home") {
                        popUpTo("onboarding") { inclusive = true }
                    }
                }
            )
        }
        composable("diagnostics") {
            AloneStatusDashboardScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("assistant") {
            AloneAssistantVoiceFeaturesScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("permissions") {
            PermissionsSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack,
                onOpenAppAccess = { navController.navigate("app_access") }
            )
        }
        composable("app_access") {
            AppNotificationAccessScreen(
                viewModel = viewModel,
                onBack = handleBack,
                onOpenAppDetail = { pkg ->
                    navController.navigate("app_notification_detail/$pkg")
                }
            )
        }
        composable("app_notification_access") {
            AppNotificationAccessScreen(
                viewModel = viewModel,
                onBack = handleBack,
                onOpenAppDetail = { pkg ->
                    navController.navigate("app_notification_detail/$pkg")
                }
            )
        }
        composable(
            route = "app_notification_detail/{packageName}",
            arguments = listOf(
                androidx.navigation.navArgument("packageName") {
                    type = androidx.navigation.NavType.StringType
                }
            )
        ) { backStackEntry ->
            val pkg = backStackEntry.arguments?.getString("packageName") ?: ""
            AppNotificationDetailScreen(
                viewModel = viewModel,
                packageName = pkg,
                onBack = handleBack
            )
        }
        composable("voice") {
            VoiceSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("wake_word") {
            WakeWordSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("automation") {
            val context = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(Unit) {
                val intent = android.content.Intent(context, com.alone.assistant.AloneAssistantActivity::class.java).apply {
                    putExtra("QUERY", "inspect automation tasks and workflows")
                    putExtra("AUTO_LISTEN", false)
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(intent)
                handleBack()
            }
        }
        composable("brain") {
            BrainSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("screen_context") {
            ScreenContextSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("tools") {
            ToolsSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("memory") {
            MemorySettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("privacy") {
            PrivacySettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("appearance") {
            AppearanceSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("liquid") {
            LiquidIntelligenceSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("notifications") {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack,
                onOpenAppAccess = { navController.navigate("app_access") }
            )
        }
        composable("message_awareness") {
            MessageAwarenessSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("device_control") {
            DeviceControlSettingsScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("about") {
            AboutAloneScreen(
                viewModel = viewModel,
                onBack = handleBack
            )
        }
        composable("github") {
            com.alone.integrations.github.GitHubAuthorizationScreen(
                onNavigateBack = handleBack
            )
        }
        composable("antigravity_settings") {
            com.alone.cloud.AloneCloudScreen()
        }
    }
}
