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
import com.alone.ui.visualizer.LiquidState

@Composable
fun LiquidIntelligenceSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "Liquid Intelligence", onBack = onBack) },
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
                    text = "LIVING LIQUID INTERFACE",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "ALONE uses a physics-driven, audio-reactive liquid water orb with refraction, caustic lighting, and reflection shaders rather than standard waveform bars.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "SHADER & VISUAL CONTROLS",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                SettingsToggleRow(
                    title = "Enable Living Orb",
                    description = "Show fluid orb simulation during voice interactions",
                    checked = settings.liquidVisualizerEnabled,
                    onCheckedChange = { viewModel.setLiquidVisualizerEnabled(it) }
                )

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Audio Reactivity",
                    description = "Deform liquid surface geometry in real time matching voice RMS",
                    checked = true,
                    onCheckedChange = { }
                )

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Glow & Reflection",
                    description = "Enable screen edge ambient glow and dynamic floor reflection",
                    checked = true,
                    onCheckedChange = { }
                )
            }

            AloneCard {
                Text(
                    text = "SUPPORTED LIQUID STATES",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                val states = LiquidState.values().joinToString(" ➔ ") { it.name }
                Text(
                    text = states,
                    color = CyberBlue,
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
