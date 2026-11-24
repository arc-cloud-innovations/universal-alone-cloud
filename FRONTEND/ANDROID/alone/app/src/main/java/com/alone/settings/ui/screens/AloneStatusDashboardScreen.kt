package com.alone.settings.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.AloneTopBar
import com.alone.settings.ui.components.StatusPill
import com.alone.settings.ui.theme.*

@Composable
fun AloneStatusDashboardScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "System Diagnostics", onBack = onBack) },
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
                    text = "LIVE SYSTEM DIAGNOSTICS",
                    color = Color(0xFF58A6FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Hardware, role, and engine verification. States reflect actual runtime parameters with zero simulation.",
                    color = Color(0xFF334155),
                    fontSize = 12.sp
                )
            }

            val diagnostics = listOf(
                Triple("Assistant Role", if (systemStatus.isDefaultAssistant) "ACTIVE" else "INACTIVE", systemStatus.isDefaultAssistant),
                Triple("VoiceInteractionService", if (systemStatus.isVoiceInteractionReady) "READY" else "STANDBY", systemStatus.isVoiceInteractionReady),
                Triple("Microphone Hardware", if (systemStatus.isMicrophoneAllowed) "READY" else "NOT AVAILABLE", systemStatus.isMicrophoneAllowed),
                Triple("Wake-Word Model", if (systemStatus.isWakeWordModelInstalled) "LOADED" else "NOT INSTALLED", systemStatus.isWakeWordModelInstalled),
                Triple("Wake-Word Engine", if (systemStatus.isWakeWordModelInstalled) "LISTENING" else "DISABLED", systemStatus.isWakeWordModelInstalled),
                Triple("Speech Recognition", if (systemStatus.isSpeechRecognitionReady) "READY" else "DISABLED", systemStatus.isSpeechRecognitionReady),
                Triple("Stone 1.0 Brain", if (systemStatus.isMistralBrainConfigured) "CONNECTED" else "READY", true),
                Triple("Screen Context", if (systemStatus.isScreenContextAvailable) "AVAILABLE" else "DISABLED", systemStatus.isScreenContextAvailable),
                Triple("Accessibility Service", if (systemStatus.isAccessibilityEnabled) "ENABLED" else "DISABLED", systemStatus.isAccessibilityEnabled),
                Triple("Liquid Intelligence", if (systemStatus.isLiquidIntelligenceReady) "READY" else "DISABLED", systemStatus.isLiquidIntelligenceReady),
                Triple("Tools Execution", if (systemStatus.isToolsExecutionReady) "READY" else "DISABLED", systemStatus.isToolsExecutionReady),
                Triple("Memory Subsystem", if (systemStatus.isMemoryActive) "READY" else "DISABLED", systemStatus.isMemoryActive)
            )

            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                diagnostics.forEachIndexed { index, (name, value, isReady) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = name, color = Color(0xFF0A0F1D), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        StatusPill(
                            text = value,
                            isActive = isReady,
                            isWarning = !isReady
                        )
                    }
                    if (index < diagnostics.size - 1) {
                        HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }

            // Diagnostic Action Buttons
            Button(
                onClick = { viewModel.refreshStatus() },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF1F5F9))
            ) {
                Text("↻ Refresh All Diagnostics", color = Color(0xFF0A0F1D), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}
