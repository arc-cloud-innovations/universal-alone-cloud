package com.alone.settings.ui.screens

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
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.AloneTopBar
import com.alone.settings.ui.components.SettingsToggleRow
import com.alone.settings.ui.components.StatusPill
import com.alone.settings.ui.theme.*

@Composable
fun WakeWordSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "Hey ALONE", onBack = onBack) },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Main Toggle Card
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                SettingsToggleRow(
                    title = "Hey ALONE Activation",
                    description = "Listen for the hotword to wake ALONE hands-free",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = { viewModel.setWakeWordEnabled(it) }
                )
            }

            // Real Engine & Model Verification Card
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "HOTWORD ENGINE & MODEL INTEGRITY",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Wake-word Status:", color = TextSecondary, fontSize = 13.sp)
                    Text(
                        text = if (systemStatus.isWakeWordModelInstalled && settings.wakeWordEnabled)
                            "Listening for 'Hey ALONE'"
                        else
                            "Wake word unavailable",
                        color = if (systemStatus.isWakeWordModelInstalled && settings.wakeWordEnabled) EmeraldGreen else AmberWarning,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Wake-word Engine:", color = TextSecondary, fontSize = 13.sp)
                    StatusPill(
                        text = if (systemStatus.isWakeWordModelInstalled) "Loaded" else "Not Loaded",
                        isActive = systemStatus.isWakeWordModelInstalled
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Microphone:", color = TextSecondary, fontSize = 13.sp)
                    StatusPill(
                        text = if (systemStatus.isMicrophoneAllowed) "Ready" else "Not Available",
                        isActive = systemStatus.isMicrophoneAllowed
                    )
                }

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 10.dp))

                Text(
                    text = systemStatus.wakeWordModelDetail,
                    color = if (systemStatus.isWakeWordModelInstalled) EmeraldGreen else AmberWarning,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                if (!systemStatus.isWakeWordModelInstalled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Notice: ALONE never fakes hotword detection using speech-to-text or volume/RMS matching. A real on-device neural model is required to process raw PCM audio locally without cloud transmission.",
                        color = TextTertiary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            // Sensitivity
            AloneCard {
                Text(
                    text = "DETECTION SENSITIVITY",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Low", "Medium", "High").forEach { sens ->
                        val isSelected = settings.wakeWordSensitivity == sens
                        OutlinedButton(
                            onClick = { viewModel.setWakeWordSensitivity(sens) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSelected) Color(0xFF1E3A8A) else DarkSurface
                            ),
                            border = ButtonDefaults.outlinedButtonBorder.copy(
                                brush = androidx.compose.ui.graphics.SolidColor(if (isSelected) CyberBlue else DarkCardBorder)
                            )
                        ) {
                            Text(text = sens, color = if (isSelected) CyberBlue else TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
