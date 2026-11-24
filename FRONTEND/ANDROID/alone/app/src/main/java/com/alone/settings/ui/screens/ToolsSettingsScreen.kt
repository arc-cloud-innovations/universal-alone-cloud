package com.alone.settings.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.AloneTopBar
import com.alone.settings.ui.components.StatusPill
import com.alone.settings.ui.theme.*

@Composable
fun ToolsSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "Tools & Actions", onBack = onBack) },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Summary Card
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "SYSTEM TOOL EXECUTION",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "ALONE executes structured Android tools safely with verification. All destructive operations (calling, messaging, deleting) require explicit user confirmation.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            val toolCategories = listOf(
                "Device Controls" to listOf(
                    "Wi-Fi & Bluetooth" to "Available",
                    "Flashlight & Volume" to "Available",
                    "Battery & Hardware Diagnostics" to "Available"
                ),
                "Navigation & Screen Automation" to listOf(
                    "System Navigation (Home, Back, Recents)" to "Available",
                    "Accessibility Click & Type" to "Enabled",
                    "Scroll & Gesture Simulation" to "Available"
                ),
                "Applications & Discovery" to listOf(
                    "App Launching & Switching" to "Available",
                    "In-App Feature Search" to "Available",
                    "Package Discovery" to "Available"
                ),
                "Media & Entertainment" to listOf(
                    "Media Controls (Play, Pause, Next)" to "Available",
                    "YouTube & Audio Streaming" to "Available"
                ),
                "Productivity & Workspace" to listOf(
                    "Calendar Events & Meetings" to "Available",
                    "File Vault & Document Notes" to "Available",
                    "Gallery & Media Indexing" to "Available"
                )
            )

            toolCategories.forEach { (catName, tools) ->
                AloneCard(modifier = Modifier.padding(bottom = 14.dp)) {
                    Text(
                        text = catName.uppercase(),
                        color = CyberBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    tools.forEachIndexed { index, (toolName, status) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = toolName, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            StatusPill(text = status, isActive = true)
                        }
                        if (index < tools.size - 1) {
                            HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}
