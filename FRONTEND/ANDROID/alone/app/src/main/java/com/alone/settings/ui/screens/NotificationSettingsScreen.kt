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
fun NotificationSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit,
    onOpenAppAccess: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val isGranted = viewModel.permissionManager.hasNotificationPermission()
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
                    text = "Notifications",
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
                            icon = FlaticonIcons.Bell,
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
            Text(
                text = "NOTIFICATION CHANNEL STATUS",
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
                    .clickable { onOpenAppAccess() }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Android Notification Access",
                        fontFamily = AloneFonts.Sans,
                        color = primaryText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isGranted) "Push alerts and app notifications active (Tap to manage apps)" else "Allow notification delivery for background alerts",
                        fontFamily = AloneFonts.Sans,
                        color = secondaryText,
                        fontSize = 12.5.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))

                if (isGranted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFDFF6DD),
                        onClick = onOpenAppAccess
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
                                viewModel.permissionManager.requestNotifications(context)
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

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAppAccess() }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Notification & Emergency Controls",
                        fontFamily = AloneFonts.Sans,
                        color = primaryText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Manage app access and configure Emergency Informing for each app",
                        fontFamily = AloneFonts.Sans,
                        color = secondaryText,
                        fontSize = 12.5.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0xFFF1F5F9), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Flaticon(
                        icon = FlaticonIcons.AngleRight,
                        tint = primaryText,
                        size = 14.dp
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 12.dp))

            Text(
                text = "MESSAGE AWARENESS & ANNOUNCEMENTS",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF8A857C),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
            )

            NotificationToggleRow(
                title = "Announce New Messages",
                description = "Speak voice announcements when new messages arrive",
                checked = settings.announceNewMessages && settings.messageAwarenessEnabled,
                onCheckedChange = { viewModel.setAnnounceNewMessages(it) }
            )

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            NotificationToggleRow(
                title = "Show Top Island Banner Frame",
                description = "Display the floating capsule frame at the top of the screen during announcements",
                checked = settings.showAssistantUiOnMessage,
                onCheckedChange = { viewModel.setShowAssistantUiOnMessage(it) }
            )

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            NotificationToggleRow(
                title = "Power Button Stops Informing",
                description = "Pressing the power button immediately silences voice announcement and stops informing",
                checked = settings.stopInformingOnPowerButton,
                onCheckedChange = { viewModel.setStopInformingOnPowerButton(it) }
            )

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 12.dp))

            Text(
                text = "ASSISTANT ALERTS",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF8A857C),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
            )

            NotificationToggleRow(
                title = "Background Task Updates",
                description = "Notify when a long-running assistant task completes in the background",
                checked = settings.assistantNotificationsEnabled,
                onCheckedChange = { }
            )

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            NotificationToggleRow(
                title = "Tool Execution Alerts",
                description = "Alert upon completion of automated calendar or device actions",
                checked = true,
                onCheckedChange = { }
            )

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            NotificationToggleRow(
                title = "Proactive Reminders",
                description = "Receive scheduled agent follow-ups and system wake-ups",
                checked = true,
                onCheckedChange = { }
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF0A0F1D),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF334155),
                fontSize = 12.5.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF58A6FF),
                uncheckedThumbColor = Color(0xFF334155),
                uncheckedTrackColor = Color(0xFFE2E8F0)
            )
        )
    }
}
