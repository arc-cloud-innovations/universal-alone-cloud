package com.alone.settings.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.brain.MistralConfig
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.AloneTopBar
import com.alone.settings.ui.components.StatusPill
import com.alone.settings.ui.theme.*

@Composable
fun AboutAloneScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "About ALONE", onBack = onBack) },
        containerColor = Color.Transparent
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
                    text = "✦ ALONE", 
                    color = Color(0xFF0A0F1D), 
                    fontSize = 22.sp, 
                    fontWeight = FontWeight.Bold,
                    fontFamily = com.alone.ui.theme.AloneFonts.Serif
                )
                Text(text = "Personal System AI Assistant", color = Color(0xFF58A6FF), fontSize = 13.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = "Version 1.0.0-production (API 35/36)", color = Color(0xFF334155), fontSize = 12.sp)

                HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 12.dp))

                val specs = listOf(
                    "AI Brain" to if (MistralConfig.activeModel == "stone-nexus-1.0") "Stone Nexus 1.0 (Cross-Device)" else "Stone 1.0 (${MistralConfig.activeModel.replace("mistral-", "stone-")})",
                    "Speech Engine" to "OpenAI Whisper (On-Device Local)",
                    "Wake Word" to "Hey ALONE",
                    "Voice Interaction" to if (systemStatus.isVoiceInteractionReady) "Ready" else "Standby",
                    "Assistant Role" to if (systemStatus.isDefaultAssistant) "Active Default" else "Inactive",
                    "Visual Interface" to "Liquid Intelligence Shader"
                )

                specs.forEach { (label, value) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = label, color = Color(0xFF334155), fontSize = 12.sp)
                        Text(text = value, color = Color(0xFF0A0F1D), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            AloneCard {
                Text(
                    text = "LICENSES & ARCHITECTURE",
                    color = Color(0xFF334155),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Built on Android VoiceInteractionService, Jetpack Compose, Stone 1.0 Engine, and whisper.cpp. Engineered for private, on-device contextual assistant workflows.",
                    color = Color(0xFF334155),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}
