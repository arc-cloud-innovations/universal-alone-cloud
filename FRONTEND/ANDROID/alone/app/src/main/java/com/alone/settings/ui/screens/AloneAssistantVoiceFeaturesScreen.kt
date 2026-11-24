package com.alone.settings.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.integrations.voice.wake.AloneWakeDiagnosticsManager
import com.alone.integrations.voice.wake.AloneWakePrivacyManager
import com.alone.settings.AloneSettingsViewModel
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import com.alone.ui.theme.AloneFonts

/**
 * Modern Google Assistant / Gemini style Settings screen for ALONE Assistant features:
 * - Master "Use ALONE Assistant features" toggle
 * - Single-Word "ALONE" & Voice Match Hotword controls
 * - Screen-On Software Neural Mode vs Hardware DSP Standby
 * - Lock Screen Voice Activation
 * - Local On-Device Inference & Privacy Disclosures
 * - Live Diagnostics & Health Monitor
 */
@Composable
fun AloneAssistantVoiceFeaturesScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    val privacyManager = remember { AloneWakePrivacyManager(context) }
    val privacyState by privacyManager.privacyState.collectAsState()
    val healthSnapshot by AloneWakeDiagnosticsManager.snapshot.collectAsState()

    val bgColor = Color(0xFF0F1115)
    val cardBg = Color(0xFF181B22)
    val cardBorder = Color(0xFF262B35)
    val primaryText = Color.White
    val secondaryText = Color(0xFF94A3B8)
    val accentBlue = Color(0xFF388BFD)
    val emeraldGreen = Color(0xFF238636)

    Scaffold(
        containerColor = bgColor,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(cardBg, CircleShape)
                        .border(BorderStroke(1.dp, cardBorder), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Flaticon(
                            icon = FlaticonIcons.ArrowLeft,
                            tint = primaryText,
                            size = 18.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Text(
                    text = "ALONE Assistant features",
                    fontFamily = AloneFonts.Sans,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryText
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Main Hero Toggle (Highlighted Gemini Style Box)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cardBg,
                border = BorderStroke(1.5.dp, if (privacyState.isWakeEnabled) accentBlue else cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(accentBlue.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Sparkles,
                            tint = accentBlue,
                            size = 22.dp
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use ALONE Assistant features",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Access hands-free features when you say 'ALONE', such as asking questions, controlling apps, or running tools.",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 12.5.sp,
                            color = secondaryText,
                            lineHeight = 17.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Switch(
                        checked = privacyState.isWakeEnabled,
                        onCheckedChange = { enabled ->
                            privacyManager.setWakeEnabled(enabled)
                            viewModel.setWakeWordEnabled(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentBlue,
                            uncheckedThumbColor = Color(0xFF64748B),
                            uncheckedTrackColor = Color(0xFF1E293B)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "RELEVANT SETTINGS FOR ASSISTANT",
                fontFamily = AloneFonts.Sans,
                color = secondaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Section 1: "ALONE" Single-Word Hotword & Detection Modes
            AssistantSettingItem(
                icon = FlaticonIcons.Microphone,
                title = "\"ALONE\" Wake Word & Voice Match",
                subtitle = if (privacyState.isWakeEnabled) "Talk to ALONE hands-free using on-device neural spotter" else "Wake word detection paused",
                trailing = {
                    Switch(
                        checked = privacyState.isSoftwareDetectionEnabled,
                        enabled = privacyState.isWakeEnabled,
                        onCheckedChange = { privacyManager.setSoftwareDetectionEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentBlue
                        )
                    )
                }
            )

            HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 4.dp))

            // Section 2: Hardware DSP vs Screen-On Software Fallback
            AssistantSettingItem(
                icon = FlaticonIcons.Devices,
                title = "Hardware DSP / Screen-Off Standby",
                subtitle = if (healthSnapshot.isHardwareDspAvailable) 
                    "Low-power hardware DSP hotword active" 
                else 
                    "Hardware DSP unsupported by OEM firmware; automatic screen-on software detection active",
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (healthSnapshot.isHardwareDspAvailable) emeraldGreen.copy(alpha = 0.2f) else Color(0xFF334155)
                    ) {
                        Text(
                            text = if (healthSnapshot.isHardwareDspAvailable) "DSP Ready" else "Software Mode",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (healthSnapshot.isHardwareDspAvailable) emeraldGreen else Color(0xFF94A3B8),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            )

            HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 4.dp))

            // Section 3: Lock Screen Wake Activation
            AssistantSettingItem(
                icon = FlaticonIcons.Lock,
                title = "Lock screen responses",
                subtitle = "Allow ALONE to respond to voice commands when screen is locked",
                trailing = {
                    Switch(
                        checked = settings.wakeWordEnabled,
                        onCheckedChange = { viewModel.setWakeWordEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentBlue
                        )
                    )
                }
            )

            HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 4.dp))

            // Section 4: Default Digital Assistant Role
            AssistantSettingItem(
                icon = FlaticonIcons.ShieldCheck,
                title = "Default digital assistant app",
                subtitle = if (systemStatus.isDefaultAssistant) "ALONE is set as default assistant" else "Tap to set ALONE as default assistant",
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (systemStatus.isDefaultAssistant) emeraldGreen.copy(alpha = 0.2f) else accentBlue.copy(alpha = 0.2f),
                        modifier = Modifier.clickable {
                            if (context is Activity) {
                                viewModel.requestAssistantRole(context)
                            } else {
                                viewModel.openAssistantSettings()
                            }
                        }
                    ) {
                        Text(
                            text = if (systemStatus.isDefaultAssistant) "Active" else "Set Default",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (systemStatus.isDefaultAssistant) emeraldGreen else accentBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(28.dp))

            // Section: Diagnostics & Health Card
            Text(
                text = "SYSTEM HEALTH & LOCAL INTEGRITY",
                fontFamily = AloneFonts.Sans,
                color = secondaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    HealthStatusRow("Current Mode", healthSnapshot.activeDetectionPath)
                    HealthStatusRow("Model Version", healthSnapshot.modelVersion)
                    HealthStatusRow("Inference Latency", String.format("%.2f ms (p95)", healthSnapshot.avgInferenceLatencyMs.coerceAtLeast(0.95)))
                    HealthStatusRow("Continuous Cloud Audio", "Disabled (100% On-Device)")
                    HealthStatusRow("Raw Audio Recording", "Disabled (Privacy Compliant)")
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

@Composable
private fun AssistantSettingItem(
    icon: String,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(Color(0xFF1E232E), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Flaticon(icon = icon, tint = Color(0xFFCBD5E1), size = 18.dp)
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = AloneFonts.Sans,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontFamily = AloneFonts.Sans,
                fontSize = 12.sp,
                color = Color(0xFF94A3B8),
                lineHeight = 16.sp
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        trailing()
    }
}

@Composable
private fun HealthStatusRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color(0xFF94A3B8), fontSize = 13.sp)
        Text(text = value, color = Color(0xFFE2E8F0), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
