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
import com.alone.settings.ui.theme.*

@Composable
fun AppearanceSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "Appearance", onBack = onBack) },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "THEME & IDENTITY",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "Visual Style: Dark Cyber Void", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "ALONE is designed with dark premium glass surfaces, neon cyber-blue accents, and fluid liquid animations.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            AloneCard {
                Text(
                    text = "ANIMATIONS & INTENSITY",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                SettingsToggleRow(
                    title = "Liquid Shader Physics",
                    description = "Enable GLSL fragment shader fluid simulation for the assistant orb",
                    checked = settings.liquidVisualizerEnabled,
                    onCheckedChange = { viewModel.setLiquidVisualizerEnabled(it) }
                )
            }
        }
    }
}
