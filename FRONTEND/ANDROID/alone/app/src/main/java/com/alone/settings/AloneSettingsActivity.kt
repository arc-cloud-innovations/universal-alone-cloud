package com.alone.settings

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alone.settings.ui.AloneSettingsNavigation
import com.alone.settings.ui.theme.AloneTheme

class AloneSettingsActivity : ComponentActivity() {

    companion object {
        const val EXTRA_START_DESTINATION = "com.alone.settings.START_DESTINATION"
    }

    private val viewModel: AloneSettingsViewModel by viewModels()
    private var currentDestination by mutableStateOf("home")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (currentDestination == "home") {
            currentDestination = intent?.getStringExtra(EXTRA_START_DESTINATION) ?: "home"
        }

        setContent {
            AloneTheme {
                AloneSettingsNavigation(
                    viewModel = viewModel,
                    startDestination = currentDestination
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_START_DESTINATION)?.let { dest ->
            currentDestination = dest
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStatus()
    }
}
