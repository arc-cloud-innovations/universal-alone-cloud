package com.alone.settings.ui.screens

import android.app.Activity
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
import androidx.compose.ui.platform.LocalContext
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
fun AssistantSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "ALONE Assistant", onBack = onBack) },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Default Assistant Status Card
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "DEFAULT ASSISTANT ROLE",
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
                    Text(
                        text = "Status: ${if (systemStatus.isDefaultAssistant) "ALONE Active" else "Not Active"}",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill(
                        text = if (systemStatus.isDefaultAssistant) "Active" else "Inactive",
                        isActive = systemStatus.isDefaultAssistant,
                        isWarning = !systemStatus.isDefaultAssistant
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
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
                        text = if (systemStatus.isDefaultAssistant) "Switch / Verify Assistant Role" else "Set ALONE as Default Assistant",
                        color = Color(0xFF0A0F1D),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Assistant Behaviors
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "ASSISTANT BEHAVIOR",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                SettingsToggleRow(
                    title = "Assistant Active",
                    description = "Allow ALONE to respond to gestures and commands",
                    checked = settings.assistantEnabled,
                    onCheckedChange = { viewModel.setAssistantEnabled(it) }
                )

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Follow-up Conversations",
                    description = "Keep listening after speaking so you can ask follow-up questions",
                    checked = settings.handsFreeMode,
                    onCheckedChange = { }
                )

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Lock-screen Assistant",
                    description = "Allow ALONE to respond when the device is locked",
                    checked = settings.lockScreenAssistantEnabled,
                    onCheckedChange = { }
                )
            }

            // Invocation Info
            AloneCard {
                Text(
                    text = "SYSTEM ACTIVATION GESTURES",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• Corner swipe or long-press home button activates VoiceInteractionSession\n• Power button assistant trigger supported on Android 12+\n• Quick Settings Tile 'ALONE' available in notification shade",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}
