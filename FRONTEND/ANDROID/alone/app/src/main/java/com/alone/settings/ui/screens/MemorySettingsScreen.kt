package com.alone.settings.ui.screens

import android.widget.Toast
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
import com.alone.settings.ui.theme.*

@Composable
fun MemorySettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = { AloneTopBar(title = "Memory", onBack = onBack) },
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
                    text = "ASSISTANT MEMORY",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                SettingsToggleRow(
                    title = "Personal Memory",
                    description = "Allow ALONE to remember user preferences across sessions",
                    checked = settings.memoryEnabled,
                    onCheckedChange = { viewModel.setMemoryEnabled(it) }
                )

                HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))

                SettingsToggleRow(
                    title = "Conversation History",
                    description = "Retain recent dialogue turns to understand context and follow-ups",
                    checked = settings.conversationHistoryEnabled,
                    onCheckedChange = { }
                )
            }

            AloneCard(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    text = "MEMORY CLEANUP",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Permanently wipe stored context or temporary conversation turns.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        viewModel.clearHistory()
                        Toast.makeText(context, "Conversation history cleared", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Clear Conversation History", color = CyberBlue)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        viewModel.clearStoredMemory()
                        Toast.makeText(context, "All stored memory reset", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7F1D1D))
                ) {
                    Text("Clear All Stored Memory", color = Color(0xFF0A0F1D))
                }
            }
        }
    }
}
