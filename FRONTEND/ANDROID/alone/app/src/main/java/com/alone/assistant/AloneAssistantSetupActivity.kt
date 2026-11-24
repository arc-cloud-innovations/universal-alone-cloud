package com.alone.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.alone.settings.ui.theme.AloneTheme

// TODO: Fresh UI rebuild for ALONE Assistant Setup
class AloneAssistantSetupActivity : ComponentActivity() {

    private lateinit var roleManager: AloneAssistantRoleManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        roleManager = AloneAssistantRoleManager(this)

        setContent {
            AloneTheme {
                ComingSoonScreen(onClose = { finish() })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        roleManager.refreshAssistantRole()
    }
}

@Composable
fun ComingSoonScreen(onClose: () -> Unit = {}) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "ALONE Assistant Setup — Coming Soon",
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF0A0F1D)
            )
        }
    }
}
