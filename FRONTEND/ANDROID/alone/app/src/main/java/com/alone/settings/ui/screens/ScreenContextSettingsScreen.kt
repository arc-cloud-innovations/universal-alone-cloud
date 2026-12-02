package com.alone.settings.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.AloneTopBar
import com.alone.settings.ui.components.SettingsToggleRow
import com.alone.settings.ui.components.StatusPill
import com.alone.settings.ui.theme.*

@Composable
fun ScreenContextSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "Screen & Context", onBack = onBack) },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Live Screen Status
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "CURRENT SCREEN CONTEXT",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Context Observation", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    StatusPill(
                        text = if (systemStatus.isScreenContextAvailable) "Available" else "Disabled",
                        isActive = systemStatus.isScreenContextAvailable
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "When invoked via system assistant gestures, ALONE captures the visible UI hierarchy and window text so you can ask questions like 'What is this about?' or 'Summarize this page'.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            // Toggles
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "CONTEXT FEEDS",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                SettingsToggleRow(
                    title = "Screen Understanding",
                    description = "Allow ALONE to extract text and interactive UI elements from your screen",
                    checked = settings.screenContextEnabled,
                    onCheckedChange = { viewModel.setScreenContextEnabled(it) }
                )

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Screenshot Context",
                    description = "Capture an assist screenshot when summoned to support visual queries",
                    checked = settings.screenshotContextEnabled,
                    onCheckedChange = { }
                )

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Accessibility Tree Context",
                    description = "Extract clickable button labels and form input fields",
                    checked = settings.accessibilityContextEnabled,
                    onCheckedChange = { }
                )
            }

            // Privacy Guarantee
            AloneCard {
                Text(
                    text = "PRIVACY GUARANTEE",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• Screenshots and screen text are NEVER captured continuously in the background.\n• Capture occurs strictly at the instant you summon ALONE.\n• Only the minimum necessary text is transmitted for the query.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
