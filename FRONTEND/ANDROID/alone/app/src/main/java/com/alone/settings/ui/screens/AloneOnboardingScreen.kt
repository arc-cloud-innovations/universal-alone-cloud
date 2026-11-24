package com.alone.settings.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.StatusPill
import com.alone.settings.ui.theme.*

@Composable
fun AloneOnboardingScreen(
    viewModel: AloneSettingsViewModel,
    onFinishOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    var attemptedRoleRequest by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Premium Logo / Sparkle Motif
        Text(text = "✦", fontSize = 48.sp, color = CyberBlue)

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "ALONE",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            letterSpacing = 2.sp
        )

        Text(
            text = "Your personal AI assistant.",
            fontSize = 15.sp,
            color = CyberBlue,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "ALONE can work across your Android device as your personal assistant.",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 8 Setup Steps Card
        AloneCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "SETUP OVERVIEW",
                color = TextTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            val steps = listOf(
                "1. Assistant Integration" to systemStatus.isDefaultAssistant,
                "2. Microphone Access" to systemStatus.isMicrophoneAllowed,
                "3. Wake Word Monitoring" to systemStatus.isWakeWordModelInstalled,
                "4. Voice Output & Whisper STT" to systemStatus.isSpeechRecognitionReady,
                "5. Screen Understanding" to systemStatus.isScreenContextAvailable,
                "6. AI Brain (Stone 1.0)" to true,
                "7. System Tools Execution" to true,
                "8. Privacy & On-Device Security" to true
            )

            steps.forEach { (step, isDone) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = step, color = TextPrimary, fontSize = 13.sp)
                    StatusPill(
                        text = if (isDone) "Ready" else "Pending",
                        isActive = isDone
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Role Card
        AloneCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "SET ALONE AS YOUR DEFAULT ASSISTANT",
                color = CyberBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (systemStatus.isDefaultAssistant) {
                Text(
                    text = "✓ ALONE is now your default assistant.",
                    color = EmeraldGreen,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            } else if (attemptedRoleRequest) {
                Text(
                    text = "ALONE can still work as an app, but system assistant features (corner swipe, lock-screen trigger) are disabled.",
                    color = AmberWarning,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            } else {
                Text(
                    text = "Tap Enable ALONE to request the official Android assistant role. The system will ask for your confirmation.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!systemStatus.isDefaultAssistant) {
                Button(
                    onClick = {
                        attemptedRoleRequest = true
                        if (context is Activity) {
                            viewModel.requestAssistantRole(context)
                        } else {
                            viewModel.openAssistantSettings()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyberBlue)
                ) {
                    Text(
                        text = if (attemptedRoleRequest) "Try Again" else "Enable ALONE",
                        color = Color(0xFF0A0F1D),
                        fontWeight = FontWeight.Bold
                    )
                }

                if (attemptedRoleRequest) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.openAssistantSettings() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Open Assistant Settings", color = CyberBlue)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Continue Button
        Button(
            onClick = {
                viewModel.permissionManager.requestMicrophone(context as Activity)
                onFinishOnboarding()
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (systemStatus.isDefaultAssistant) NeonEmerald else CyberBlue
            )
        ) {
            Text(
                text = if (systemStatus.isDefaultAssistant) "Enter ALONE ➔" else "Continue to Settings ➔",
                color = Color(0xFF0A0F1D),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
