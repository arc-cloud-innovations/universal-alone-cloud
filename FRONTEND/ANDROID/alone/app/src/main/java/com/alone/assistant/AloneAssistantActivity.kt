package com.alone.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.alone.MainActivity
import com.alone.assistant.digital.AloneDigitalAssistantController
import com.alone.assistant.digital.AloneNeuralCoreScreen
import com.alone.settings.ui.theme.AloneTheme

/**
 * Native Android System Digital Assistant Activity (ACTION_ASSIST / ACTION_VOICE_COMMAND).
 * Displays the 3D ALONE Neural Core Digital AI Assistant connected to Mistral/Ollama & the ALONE App.
 */
class AloneAssistantActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Ensure 100% transparent window background so opened applications show through
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = 40
            }
        }

        val initialQuery = intent?.getStringExtra("QUERY")?.trim()
        val startExpanded = intent?.getBooleanExtra("START_EXPANDED_TERMINAL", false) ?: false
        val autoSummary = intent?.getStringExtra("AUTO_ACTIVATED_SUMMARY")?.trim()
        val autoListen = if (!initialQuery.isNullOrBlank() || startExpanded || !autoSummary.isNullOrBlank()) false else (intent?.getBooleanExtra("AUTO_LISTEN", true) ?: true)

        val assistantController = AloneDigitalAssistantController.getInstance(applicationContext)
        if (startExpanded || !autoSummary.isNullOrBlank()) {
            assistantController.setChatOpen(true)
        }
        if (!autoSummary.isNullOrBlank()) {
            assistantController.announceJarvisSummary(autoSummary)
        } else if (!initialQuery.isNullOrBlank()) {
            assistantController.submitQuery(initialQuery)
        }

        setContent {
            val view = androidx.compose.ui.platform.LocalView.current
            if (!view.isInEditMode) {
                androidx.compose.runtime.SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = false
                    controller.isAppearanceLightNavigationBars = false
                }
            }

            // useScreenGradient = false ensures the underlying opened application is visible through the glass
            AloneTheme(useScreenGradient = false) {
                AloneNeuralCoreScreen(
                    autoStartListening = autoListen,
                    startExpandedTerminal = startExpanded,
                    transparentOverlay = true,
                    onNavigateBack = { finish() },
                    onNavigateRoute = { route ->
                        val mainIntent = Intent(this@AloneAssistantActivity, MainActivity::class.java).apply {
                            putExtra("NAVIGATE_TO", route)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(mainIntent)
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val assistantController = AloneDigitalAssistantController.getInstance(applicationContext)
        val startExpanded = intent.getBooleanExtra("START_EXPANDED_TERMINAL", false)
        val autoSummary = intent.getStringExtra("AUTO_ACTIVATED_SUMMARY")?.trim()
        if (startExpanded || !autoSummary.isNullOrBlank()) {
            assistantController.setChatOpen(true)
        }
        if (!autoSummary.isNullOrBlank()) {
            assistantController.announceJarvisSummary(autoSummary)
        } else {
            val query = intent.getStringExtra("QUERY")?.trim()
            if (!query.isNullOrBlank()) {
                assistantController.submitQuery(query)
            }
        }
    }
}
