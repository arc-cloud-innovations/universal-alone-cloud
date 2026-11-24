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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.settings.AloneSettingsViewModel
import com.alone.settings.ui.components.AloneCard
import com.alone.settings.ui.components.AloneTopBar
import com.alone.settings.ui.components.StatusPill
import com.alone.settings.ui.theme.*

@Composable
fun DeviceControlSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val systemStatus by viewModel.systemStatus.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "Device Control", onBack = onBack) },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "ACCESSIBILITY SERVICE AUTOMATION",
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
                    Text(text = "Accessibility Service", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    StatusPill(
                        text = if (systemStatus.isAccessibilityEnabled) "Enabled" else "Disabled",
                        isActive = systemStatus.isAccessibilityEnabled,
                        isWarning = !systemStatus.isAccessibilityEnabled
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Android Accessibility Service gives ALONE the ability to interact with supported applications on your screen. ALONE uses this to read what is displayed, click buttons, and type text when you command it (e.g. 'Search YouTube for music').",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.permissionManager.openAccessibilitySettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyberBlue)
                ) {
                    Text(
                        text = if (systemStatus.isAccessibilityEnabled) "Open Accessibility Settings" else "Enable Accessibility",
                        color = Color(0xFF0A0F1D),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            AloneCard {
                Text(
                    text = "RESTRICTED SETTINGS HELP",
                    color = AmberWarning,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "If Android 13+ displays 'Restricted setting' when trying to toggle ALONE:\n\n1. Open Android Settings ➔ Apps ➔ ALONE\n2. Tap the 3 dots in top-right corner\n3. Select 'Allow restricted settings'\n4. Return here and tap 'Enable Accessibility'",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}
