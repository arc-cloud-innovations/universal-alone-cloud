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
import com.alone.settings.AloneSettingsViewModel
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import com.alone.ui.theme.AloneFonts

@Composable
fun PermissionsSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit,
    onOpenAppAccess: () -> Unit = {}
) {
    val context = LocalContext.current
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    val bgColor = Color.Transparent
    val primaryText = Color(0xFF0A0F1D)
    val secondaryText = Color(0xFF334155)
    val cardBorder = Color(0xFFE2E8F0)

    Scaffold(
        containerColor = bgColor,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color(0xFFF1F5F9), CircleShape)
                        .border(BorderStroke(1.dp, cardBorder), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.ArrowLeft,
                            tint = primaryText,
                            size = 18.dp
                        )
                    }
                }

                Text(
                    text = "Permissions",
                    fontFamily = AloneFonts.Serif,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color(0xFFF1F5F9), CircleShape)
                        .border(BorderStroke(1.dp, cardBorder), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = { viewModel.permissionManager.openAppSystemSettings(context) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Shield,
                            tint = primaryText,
                            size = 18.dp
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Header Hero Badge matching FirstLaunchPermissionDialog / ALONE style
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF1F5F9))
                    .border(BorderStroke(1.dp, cardBorder), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Flaticon(
                    icon = FlaticonIcons.Shield,
                    tint = primaryText,
                    size = 26.dp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "App Permissions",
                fontFamily = AloneFonts.Serif,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = primaryText
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "To enable intelligent voice assistance, device automation, and on-device context, ALONE needs the following permissions:",
                fontFamily = AloneFonts.Sans,
                fontSize = 13.5.sp,
                color = secondaryText,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // 1. Default Digital Assistant
            PermissionCardRow(
                icon = FlaticonIcons.Sparkles,
                badgeBg = Color(0xFFF1F5F9),
                badgeBorder = Color(0xFFE2E8F0),
                iconTint = Color(0xFF0A0F1D),
                title = "Default Digital Assistant",
                description = "Set ALONE as your primary phone assistant for quick hardware & vocal invocation.",
                isGranted = systemStatus.isDefaultAssistant,
                onRequest = { viewModel.openAssistantSettings() }
            )

            // 2. Overlay Across Apps
            PermissionCardRow(
                icon = FlaticonIcons.Apps,
                badgeBg = Color(0xFFF1F5F9),
                badgeBorder = Color(0xFFE2E8F0),
                iconTint = Color(0xFF0A0F1D),
                title = "Overlay Across Apps",
                description = "Draw the intelligent floating HUD and interaction tools over other applications.",
                isGranted = viewModel.permissionManager.hasOverlayPermission(),
                onRequest = { viewModel.permissionManager.openOverlaySettings(context) }
            )

            // 3. Accessibility Automation
            PermissionCardRow(
                icon = FlaticonIcons.SettingsSliders,
                badgeBg = Color(0xFFF1F5F9),
                badgeBorder = Color(0xFFE2E8F0),
                iconTint = Color(0xFF0A0F1D),
                title = "Accessibility Automation",
                description = "Enables autonomous UI navigation, app interaction, clicks, and gestures.",
                isGranted = systemStatus.isAccessibilityEnabled,
                onRequest = { viewModel.permissionManager.openAccessibilitySettings(context) }
            )

            // 4. Microphone & Speech
            PermissionCardRow(
                icon = FlaticonIcons.MicrophoneAlt,
                badgeBg = Color(0xFFF1F5F9),
                badgeBorder = Color(0xFFE2E8F0),
                iconTint = Color(0xFF0A0F1D),
                title = "Microphone & Speech",
                description = "Continuous vocal reasoning, on-device Whisper listening, and voice commands.",
                isGranted = systemStatus.isMicrophoneAllowed,
                onRequest = {
                    (context as? Activity)?.let { act ->
                        viewModel.permissionManager.requestMicrophone(act)
                    }
                }
            )

            // 5. Notification Access
            PermissionCardRow(
                icon = FlaticonIcons.Bell,
                badgeBg = Color(0xFFF1F5F9),
                badgeBorder = Color(0xFFE2E8F0),
                iconTint = Color(0xFF0A0F1D),
                title = "Notification Access",
                description = "Monitor incoming task completions, smart reminders, and context triggers.",
                isGranted = viewModel.isNotificationAccessGranted(),
                onRequest = onOpenAppAccess
            )

            // 6. Call Notifications
            var callGranted by remember { mutableStateOf(viewModel.isCallNotificationsGranted()) }

            LaunchedEffect(Unit) {
                callGranted = viewModel.isCallNotificationsGranted()
            }

            PermissionCardRow(
                icon = FlaticonIcons.BellRing,
                badgeBg = Color(0xFFF1F5F9),
                badgeBorder = Color(0xFFE2E8F0),
                iconTint = Color(0xFF0A0F1D),
                title = "Call Notifications",
                description = "Read incoming caller details from Contacts, ask to answer or end calls, and support Auto Mode.",
                isGranted = callGranted,
                onRequest = {
                    (context as? Activity)?.let { act ->
                        viewModel.permissionManager.requestCallNotifications(act)
                    }
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Primary Action: Open System App Settings
            Button(
                onClick = { viewModel.permissionManager.openAppSystemSettings(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF1F5F9),
                    contentColor = Color(0xFF0A0F1D)
                )
            ) {
                Text(
                    text = "Open System App Settings",
                    fontFamily = AloneFonts.Sans,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF0A0F1D)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PermissionCardRow(
    icon: String,
    badgeBg: Color,
    badgeBorder: Color,
    iconTint: Color,
    title: String,
    description: String,
    isGranted: Boolean,
    onRequest: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        onClick = onRequest
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Icon Badge
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(BorderStroke(1.dp, badgeBorder), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Flaticon(
                    icon = icon,
                    tint = iconTint,
                    size = 20.dp
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Center Content
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = AloneFonts.Serif,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF0A0F1D)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    fontFamily = AloneFonts.Sans,
                    fontSize = 12.sp,
                    color = Color(0xFF334155),
                    lineHeight = 16.sp
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Right Status Badge / Action Button
            if (isGranted) {
                Box(
                    modifier = Modifier
                        .background(Color(0xFF238636).copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                        .border(BorderStroke(1.dp, Color(0xFF238636)), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFF3FB950), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Granted",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF3FB950)
                        )
                    }
                }
            } else {
                Button(
                    onClick = onRequest,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF238636),
                        contentColor = Color(0xFF0A0F1D)
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "Enable",
                        fontFamily = AloneFonts.Sans,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0A0F1D)
                    )
                }
            }
        }
    }
}
