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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.brain.MistralConfig
import com.alone.brain.StoneConfig
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.AloneTopBar
import com.alone.settings.ui.components.SettingsToggleRow
import com.alone.settings.ui.components.StatusPill
import com.alone.ui.theme.AloneFonts

@Composable
fun BrainSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    val bgCanvas = Color.Transparent
    val textPrimary = Color(0xFF0A0F1D)
    val textSecondary = Color(0xFF475569)
    val textTertiary = Color(0xFF64748B)
    val accentTerracotta = Color(0xFF58A6FF)
    val borderLight = Color(0xFFE2E8F0)
    val cardBg = Color(0xFFF8FAFC)

    Scaffold(
        topBar = { AloneTopBar(title = "AI Brain", onBack = onBack) },
        containerColor = bgCanvas
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(bgCanvas)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Brain Overview Card
            AloneCard(
                modifier = Modifier.padding(bottom = 16.dp),
                backgroundColor = Color(0xFFF8FAFC),
                borderColor = borderLight
            ) {
                Text(
                    text = "INTELLIGENCE ENGINE",
                    color = accentTerracotta,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Stone 1.0 Brain",
                        color = textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = AloneFonts.Serif
                    )
                    StatusPill(text = "Connected", isActive = systemStatus.isMistralBrainConfigured)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Advanced multimodal planning, tool calling, and screen understanding.",
                    color = textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            // Model Selection Card
            AloneCard(
                modifier = Modifier.padding(bottom = 16.dp),
                backgroundColor = Color(0xFFF8FAFC),
                borderColor = borderLight
            ) {
                Text(
                    text = "GOOGLE ANTIGRAVITY ENGINE SELECTION",
                    color = textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                val models = listOf(
                    Triple(StoneConfig.MODEL_ANTIGRAVITY_AUTO, "Google Antigravity Auto (Recommended)", "Official Google Antigravity agy v1.5.14 Cloud Bridge & Autonomous Intelligence"),
                    Triple(StoneConfig.MODEL_ANTIGRAVITY_CODE, "Antigravity Coding Engine", "Official CLI stream-json agent with live workspace code generation & diffs"),
                    Triple(StoneConfig.MODEL_ANTIGRAVITY_FAST, "Antigravity Instant Edge Router", "Ultra-low latency device NLU & verified factual knowledge retrieval"),
                    Triple(StoneConfig.MODEL_ANTIGRAVITY_DEEP, "Antigravity Deep Reasoning", "Multi-turn multi-agent deep research, task orchestration & automated verification")
                )

                models.forEach { (modelId, label, desc) ->
                    val currentModel = settings.selectedMistralModel.let {
                        if (it.isBlank() || it.contains("ministral", ignoreCase = true) || it.contains("mistral", ignoreCase = true)) {
                            StoneConfig.MODEL_ANTIGRAVITY_AUTO
                        } else {
                            it
                        }
                    }
                    val isSelected = currentModel == modelId
                    OutlinedButton(
                        onClick = { viewModel.setMistralModel(modelId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isSelected) Color(0xFFF1F5F9) else cardBg
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) accentTerracotta else borderLight
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color(0xFF0A0F1D) else Color(0xFF475569),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = desc, color = Color(0xFF475569), fontSize = 11.sp)
                        }
                    }
                }
            }

            // Capabilities & Reasoning
            AloneCard(
                modifier = Modifier.padding(bottom = 16.dp),
                backgroundColor = Color(0xFFF8FAFC),
                borderColor = borderLight
            ) {
                Text(
                    text = "COGNITIVE CAPABILITIES",
                    color = textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                SettingsToggleRow(
                    title = "Reasoning & Planning",
                    description = "Deconstruct complex requests into structured multi-step actions",
                    checked = settings.reasoningMode,
                    onCheckedChange = { viewModel.setReasoningMode(it) }
                )

                HorizontalDivider(color = Color(0xFF0A0F1D), modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Tool Calling",
                    description = "Allow the AI Brain to invoke Android system actions and apps",
                    checked = settings.toolCallingEnabled,
                    onCheckedChange = { viewModel.setToolCallingEnabled(it) }
                )

                HorizontalDivider(color = Color(0xFF0A0F1D), modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Web Access",
                    description = "Allow real-time search queries and external web retrieval",
                    checked = settings.webAccessEnabled,
                    onCheckedChange = { viewModel.setWebAccess(it) }
                )
            }

            // Security & Credentials Card
            AloneCard(
                backgroundColor = cardBg,
                borderColor = borderLight
            ) {
                Text(
                    text = "CREDENTIALS & SECURITY",
                    color = textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = """• API keys are stored in encrypted hardware keystore backing
• Secret credentials are never logged or exposed in client UI
• Cloud requests use end-to-end TLS encryption""",
                    color = textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
