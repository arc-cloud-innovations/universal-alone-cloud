package com.alone.settings.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.settings.AloneSettingsViewModel
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import com.alone.ui.theme.AloneFonts

@Composable
fun VoiceSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    val bgColor = Color.Transparent
    val primaryText = Color(0xFF0A0F1D)
    val secondaryText = Color(0xFF334155)

    Scaffold(
        containerColor = bgColor,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0xFFF1F5F9), CircleShape)
                        .border(androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.ArrowLeft,
                            tint = primaryText,
                            size = 18.dp
                        )
                    }
                }

                Text(
                    text = "Voice",
                    fontFamily = AloneFonts.Serif,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Medium,
                    color = primaryText,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0xFFF1F5F9), CircleShape)
                        .border(androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = {},
                        modifier = Modifier.size(42.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Microphone,
                            tint = primaryText,
                            size = 18.dp
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Hardware Status
            Text(
                text = "MICROPHONE HARDWARE",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF8A857C),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Microphone Access",
                        fontFamily = AloneFonts.Sans,
                        color = primaryText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (systemStatus.isMicrophoneAllowed)
                            "Audio input active for speech recognition and whisper detection"
                        else
                            "Microphone permission is denied. Enable to use hands-free voice commands",
                        fontFamily = AloneFonts.Sans,
                        color = secondaryText,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                if (systemStatus.isMicrophoneAllowed) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFDFF6DD)
                    ) {
                        Text(
                            text = "Allowed",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1F883D),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            if (context is Activity) {
                                viewModel.permissionManager.requestMicrophone(context)
                            } else {
                                viewModel.permissionManager.openAppSystemSettings(context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF238636)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Allow",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0A0F1D)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 12.dp))

            // Speech Input & Models
            Text(
                text = "SPEECH INPUT & MODELS",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF8A857C),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
            )

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    text = "STT Engine",
                    fontFamily = AloneFonts.Sans,
                    color = primaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "OpenAI Whisper (On-device ggml-tiny.en-q5_1 · 32 MB)",
                    fontFamily = AloneFonts.Sans,
                    color = secondaryText,
                    fontSize = 12.5.sp
                )
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    text = "Speech Language",
                    fontFamily = AloneFonts.Sans,
                    color = primaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = settings.selectedLanguage.ifBlank { "English (US)" },
                    fontFamily = AloneFonts.Sans,
                    color = Color(0xFF1F883D),
                    fontSize = 12.5.sp
                )
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Voice Interruption",
                        fontFamily = AloneFonts.Sans,
                        color = primaryText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Allow speaking over ALONE while it is responding",
                        fontFamily = AloneFonts.Sans,
                        color = secondaryText,
                        fontSize = 12.5.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = settings.voiceInterruptionEnabled,
                    onCheckedChange = { },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF58A6FF),
                        uncheckedThumbColor = Color(0xFF334155),
                        uncheckedTrackColor = Color(0xFFE2E8F0)
                    )
                )
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 12.dp))

            // Voice Output / TTS
            Text(
                text = "VOICE OUTPUT & TTS",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF8A857C),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
            )

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    text = "Speech Speed: ${String.format("%.1f", settings.speechSpeed)}x",
                    fontFamily = AloneFonts.Sans,
                    color = primaryText,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Slider(
                    value = settings.speechSpeed,
                    onValueChange = { viewModel.setSpeechSpeed(it) },
                    valueRange = 0.7f..1.5f,
                    steps = 7,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color(0xFF58A6FF),
                        inactiveTrackColor = Color(0xFFE2E8F0)
                    )
                )
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    text = "Voice Persona",
                    fontFamily = AloneFonts.Sans,
                    color = primaryText,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Natural AI", "Warm", "Direct").forEach { voice ->
                        val isSelected = settings.selectedVoice == voice
                        Surface(
                            onClick = { viewModel.setSelectedVoice(voice) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color(0xFF238636) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isSelected) Color(0xFF2EA043) else Color(0xFFE2E8F0))
                        ) {
                            Text(
                                text = voice,
                                fontFamily = AloneFonts.Sans,
                                color = if (isSelected) Color(0xFF0A0F1D) else Color(0xFF334155),
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
