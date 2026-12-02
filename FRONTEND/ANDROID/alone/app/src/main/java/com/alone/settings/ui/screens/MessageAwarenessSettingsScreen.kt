package com.alone.settings.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.notifications.engine.MessageAwarenessDebugTracker
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.AloneTopBar
import com.alone.settings.ui.components.SettingsToggleRow
import com.alone.settings.ui.components.StatusPill
import com.alone.settings.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MessageAwarenessSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val debugInfo by MessageAwarenessDebugTracker.debugInfo.collectAsState()
    val scrollState = rememberScrollState()
    val isAccessGranted = viewModel.isNotificationAccessGranted()

    Scaffold(
        topBar = { AloneTopBar(title = "Message Awareness", onBack = onBack) },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // 1. Notification Access Permission Banner
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "NOTIFICATION ACCESS",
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
                        text = if (isAccessGranted) "Notification Access ● Enabled" else "Notification Access ○ Not Enabled",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill(
                        text = if (isAccessGranted) "Granted" else "Required",
                        isActive = isAccessGranted,
                        isWarning = !isAccessGranted
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "ALONE needs Notification Access to detect new notifications and provide message awareness while you use your device.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.openNotificationAccessSettings() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAccessGranted) DarkCardBorder else CyberBlue
                    )
                ) {
                    Text(
                        text = if (isAccessGranted) "Open System Settings" else "Grant Notification Access",
                        color = if (isAccessGranted) TextPrimary else DarkBackground,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 2. Core Behavior Settings
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "MESSAGE ANNOUNCEMENTS",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                SettingsToggleRow(
                    title = "Enable Message Awareness",
                    description = "Detect incoming messages and activate ALONE",
                    checked = settings.messageAwarenessEnabled,
                    onCheckedChange = { viewModel.setMessageAwarenessEnabled(it) }
                )

                HorizontalDivider(color = DarkCardBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))

                SettingsToggleRow(
                    title = "Announce New Messages",
                    description = "Speak voice announcements when new messages arrive",
                    checked = settings.announceNewMessages && settings.messageAwarenessEnabled,
                    onCheckedChange = { viewModel.setAnnounceNewMessages(it) }
                )

                HorizontalDivider(color = DarkCardBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))

                SettingsToggleRow(
                    title = "Speak Sender Name",
                    description = "Include who sent the message in the voice announcement",
                    checked = settings.speakSenderName && settings.messageAwarenessEnabled,
                    onCheckedChange = { viewModel.setSpeakSenderName(it) }
                )

                HorizontalDivider(color = DarkCardBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))

                SettingsToggleRow(
                    title = "Speak Message Content",
                    description = "Read private message text aloud (Off by default for privacy)",
                    checked = settings.speakMessageContent && settings.messageAwarenessEnabled,
                    onCheckedChange = { viewModel.setSpeakMessageContent(it) }
                )

                HorizontalDivider(color = DarkCardBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))

                SettingsToggleRow(
                    title = "Show ALONE Assistant UI",
                    description = "Display the Living Liquid wave interface during announcements",
                    checked = settings.showAssistantUiOnMessage && settings.messageAwarenessEnabled,
                    onCheckedChange = { viewModel.setShowAssistantUiOnMessage(it) }
                )
            }

            // 3. Interruption & Privacy Controls
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "INTERRUPTION & PRIVACY CONTROLS",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                SettingsToggleRow(
                    title = "During Phone Calls",
                    description = "Suppress announcements when in an active call",
                    checked = settings.suppressDuringCalls,
                    onCheckedChange = { viewModel.setSuppressDuringCalls(it) }
                )

                HorizontalDivider(color = DarkCardBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))

                SettingsToggleRow(
                    title = "During Do Not Disturb",
                    description = "Silence announcements when DND or Priority mode is on",
                    checked = settings.suppressDuringDnd,
                    onCheckedChange = { viewModel.setSuppressDuringDnd(it) }
                )

                HorizontalDivider(color = DarkCardBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))

                SettingsToggleRow(
                    title = "During Gaming / Fullscreen",
                    description = "Suppress audio interruptions during gaming",
                    checked = settings.suppressDuringGaming,
                    onCheckedChange = { viewModel.setSuppressDuringGaming(it) }
                )
            }

            // 4. Diagnostic & Debug Status Card (Section 29)
            AloneCard(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = "DIAGNOSTIC STATUS (DEBUG)",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Notification Access: ${if (isAccessGranted) "ENABLED" else "DISABLED"}",
                    color = if (isAccessGranted) CyberBlue else CrimsonError,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))

                val timeStr = if (debugInfo.timestamp > 0) {
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(debugInfo.timestamp))
                } else "None"

                Text(text = "Last Event: ${debugInfo.statusOrReason}", color = TextSecondary, fontSize = 12.sp)
                Text(text = "Application: ${debugInfo.applicationName} (${debugInfo.packageName})", color = TextSecondary, fontSize = 12.sp)
                Text(text = "Sender: ${debugInfo.senderMasked}", color = TextSecondary, fontSize = 12.sp)
                Text(text = "Processed: ${if (debugInfo.wasProcessed) "YES" else "NO"} | Activated: ${if (debugInfo.wasActivated) "YES" else "NO"}", color = TextSecondary, fontSize = 12.sp)
                Text(text = "Timestamp: $timeStr", color = TextTertiary, fontSize = 11.sp)

                if (debugInfo.announcement.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = "Announcement: \"${debugInfo.announcement}\"", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
