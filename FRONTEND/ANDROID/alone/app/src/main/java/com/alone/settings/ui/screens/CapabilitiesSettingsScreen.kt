package com.alone.settings.ui.screens

import android.widget.Toast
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

private val ScreenBg = Color.Transparent
private val CardBg = Color(0xFFF8FAFC)
private val CardBorderColor = Color(0xFFE2E8F0)
private val PrimaryText = Color(0xFF0A0F1D)
private val SecondaryText = Color(0xFF334155)
private val EmeraldGreen = Color(0xFF3FB950)

@Composable
fun CapabilitiesSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    var brainEnabled by remember { mutableStateOf(true) }
    var screenContextEnabled by remember { mutableStateOf(systemStatus.isScreenContextAvailable) }
    var deviceControlEnabled by remember { mutableStateOf(systemStatus.isAccessibilityEnabled) }
    var webAccessEnabled by remember { mutableStateOf(settings.webAccessEnabled) }
    var memoryEnabled by remember { mutableStateOf(settings.memoryEnabled) }

    Scaffold(
        containerColor = ScreenBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back Button (Circle with border)
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF1F5F9))
                        .border(BorderStroke(1.dp, CardBorderColor), CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Flaticon(
                        icon = FlaticonIcons.ArrowLeft,
                        tint = PrimaryText,
                        size = 18.dp
                    )
                }

                // Centered "Capabilities" in Newsreader Serif font
                Text(
                    text = "Capabilities",
                    fontFamily = AloneFonts.Serif,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Medium,
                    color = PrimaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                // Info Button
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0xFFF1F5F9), CircleShape)
                        .border(BorderStroke(1.dp, CardBorderColor), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = {
                            Toast.makeText(context, "Autonomous agent capabilities and tools", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(42.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Info,
                            tint = PrimaryText,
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
            // --- SECTION 1: CORE AI MODULES ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "INTELLIGENCE MODULES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryText,
                    letterSpacing = 0.5.sp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CapabilityItemRow(
                        flaticon = FlaticonIcons.Terminal,
                        title = "ALONE Brain",
                        description = "Mistral NeMo & local reasoning engine",
                        enabled = brainEnabled,
                        onToggle = { brainEnabled = !brainEnabled }
                    )

                    HorizontalDivider(color = CardBorderColor, thickness = 0.8.dp)

                    CapabilityItemRow(
                        flaticon = FlaticonIcons.Devices,
                        title = "Screen Context",
                        description = "Real-time visual comprehension of display",
                        enabled = screenContextEnabled,
                        onToggle = { screenContextEnabled = !screenContextEnabled }
                    )

                    HorizontalDivider(color = CardBorderColor, thickness = 0.8.dp)

                    CapabilityItemRow(
                        flaticon = FlaticonIcons.Smartphone,
                        title = "Device Automation",
                        description = "Control apps, settings, and media hands-free",
                        enabled = deviceControlEnabled,
                        onToggle = { deviceControlEnabled = !deviceControlEnabled }
                    )

                    HorizontalDivider(color = CardBorderColor, thickness = 0.8.dp)

                    CapabilityItemRow(
                        flaticon = FlaticonIcons.Globe,
                        title = "Web Intelligence",
                        description = "Live internet search and ground truth verification",
                        enabled = webAccessEnabled,
                        onToggle = {
                            webAccessEnabled = !webAccessEnabled
                            viewModel.setWebAccess(webAccessEnabled)
                        }
                    )

                    HorizontalDivider(color = CardBorderColor, thickness = 0.8.dp)

                    CapabilityItemRow(
                        flaticon = FlaticonIcons.Bookmark,
                        title = "Continuous Memory",
                        description = "Vector context sync and long-term user recall",
                        enabled = memoryEnabled,
                        onToggle = {
                            memoryEnabled = !memoryEnabled
                            viewModel.setMemoryEnabled(memoryEnabled)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

@Composable
private fun CapabilityItemRow(
    flaticon: String,
    title: String,
    description: String,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(Color(0xFFF1F5F9), CircleShape)
                .border(BorderStroke(1.dp, Color(0xFFE2E8F0)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Flaticon(
                icon = flaticon,
                tint = Color(0xFF0A0F1D),
                size = 17.dp
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = AloneFonts.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = PrimaryText
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = description,
                fontFamily = AloneFonts.Sans,
                fontSize = 12.sp,
                color = SecondaryText,
                lineHeight = 16.sp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Claude-style custom pill switch
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (enabled) Color(0xFF238636) else Color(0xFFF1F5F9),
            border = BorderStroke(1.dp, if (enabled) Color(0xFF238636) else Color(0xFFE2E8F0)),
            modifier = Modifier.clickable(onClick = onToggle)
        ) {
            Text(
                text = if (enabled) "On" else "Off",
                color = Color(0xFF0A0F1D),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun ConnectorItemRow(
    flaticon: String,
    title: String,
    subtitle: String,
    status: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(Color(0xFFF1F5F9), CircleShape)
                .border(BorderStroke(1.dp, Color(0xFFE2E8F0)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Flaticon(
                icon = flaticon,
                tint = Color(0xFF0A0F1D),
                size = 17.dp
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = AloneFonts.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = PrimaryText
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                fontFamily = AloneFonts.Sans,
                fontSize = 12.sp,
                color = SecondaryText
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF238636).copy(alpha = 0.2f),
            border = BorderStroke(1.dp, Color(0xFF238636))
        ) {
            Text(
                text = status,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = EmeraldGreen,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
