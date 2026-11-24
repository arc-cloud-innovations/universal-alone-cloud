package com.alone.settings.ui.screens

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import com.alone.ui.theme.AloneFonts
import kotlinx.coroutines.launch

@Composable
fun PrivacySettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val permissions = viewModel.permissionManager.getAllPermissionStatuses()
    val userProfile by viewModel.userProfile.collectAsState()

    var showDeleteAccountDialog by remember { mutableStateOf(false) }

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
                    text = "Privacy",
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
                            icon = FlaticonIcons.Shield,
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
            // Local Processing Notice
            Text(
                text = "ON-DEVICE PRIVACY GUARANTEE",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF1F883D),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
            )

            Text(
                text = "ALONE does not continuously send microphone audio to the cloud merely to detect the wake word. Wake-word monitoring and local speech recognition run directly on your hardware.",
                fontFamily = AloneFonts.Sans,
                color = secondaryText,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 8.dp))

            // System Permissions Audit
            Text(
                text = "SYSTEM PERMISSION AUDIT",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF8A857C),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
            )

            permissions.forEachIndexed { index, perm ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = perm.title,
                            fontFamily = AloneFonts.Sans,
                            color = primaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = perm.description,
                            fontFamily = AloneFonts.Sans,
                            color = secondaryText,
                            fontSize = 12.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    if (perm.isGranted) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFDFF6DD)
                        ) {
                            Text(
                                text = "Allowed",
                                fontFamily = AloneFonts.Sans,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF1F883D),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFEBE9)
                        ) {
                            Text(
                                text = "Denied",
                                fontFamily = AloneFonts.Sans,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFCF222E),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (index < permissions.size - 1) {
                    HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 4.dp))
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 12.dp))

            // App Settings Shortcut
            Button(
                onClick = { viewModel.permissionManager.openAppSystemSettings(context) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF1F5F9)),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Text(
                    text = "Open Android App Settings",
                    fontFamily = AloneFonts.Sans,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF0A0F1D)
                )
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 16.dp))

            // Danger Zone: Account & Data Deletion
            Text(
                text = "DATA ERASURE & ACCOUNT DELETION",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFFCF222E),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Text(
                text = "Permanently delete your ALONE account, profile, all GitHub connections, memories, and cloud tasks by entering your sign-in email.",
                fontFamily = AloneFonts.Sans,
                color = secondaryText,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Button(
                onClick = { showDeleteAccountDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2D1619)
                ),
                border = BorderStroke(1.dp, Color(0xFF6E2A2E)),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Flaticon(icon = FlaticonIcons.Trash, tint = Color(0xFFCF222E), size = 16.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Delete Account & All Data",
                        fontFamily = AloneFonts.Sans,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFCF222E)
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showDeleteAccountDialog) {
        var enteredEmail by remember { mutableStateOf("") }
        var isDeleting by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        val targetEmail = userProfile.email.trim()
        val isEmailMatch = enteredEmail.trim().equals(targetEmail, ignoreCase = true) && targetEmail.isNotEmpty()
        val logoutRed = Color(0xFFCF222E)
        val borderColor = Color(0xFFE2E8F0)

        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteAccountDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Flaticon(icon = FlaticonIcons.Trash, tint = logoutRed, size = 20.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Delete Account",
                        fontFamily = AloneFonts.Serif,
                        fontWeight = FontWeight.Bold,
                        color = logoutRed,
                        fontSize = 20.sp
                    )
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = Color(0xFF2D1619),
                        border = BorderStroke(1.dp, Color(0xFF6E2A2E)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "IRREVERSIBLE ACTION",
                                color = Color(0xFFFF7B72),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "This will permanently purge your user profile, connections, authorized repositories, device enrollments, cloud tasks, conversation history, and memories.",
                                color = Color(0xFFFFA198),
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Type your Sign In email below to confirm deletion:",
                        fontSize = 13.5.sp,
                        color = primaryText,
                        lineHeight = 18.sp
                    )

                    if (targetEmail.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = targetEmail,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0969DA)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = enteredEmail,
                        onValueChange = { 
                            enteredEmail = it
                            errorMessage = null
                        },
                        placeholder = { Text(targetEmail.ifEmpty { "user@example.com" }, fontSize = 13.sp, color = secondaryText) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        enabled = !isDeleting,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (isEmailMatch) logoutRed else primaryText,
                            unfocusedBorderColor = borderColor,
                            focusedTextColor = primaryText,
                            unfocusedTextColor = primaryText
                        )
                    )

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = errorMessage ?: "",
                            color = logoutRed,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }

                    if (isDeleting) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = logoutRed
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Purging cloud account and data...", fontSize = 12.5.sp, color = secondaryText)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeleting = true
                        errorMessage = null
                        coroutineScope.launch {
                            val res = viewModel.deleteAccountAndAllData(enteredEmail.trim())
                            isDeleting = false
                            if (res.isSuccess) {
                                showDeleteAccountDialog = false
                                Toast.makeText(context, "Account and all data permanently deleted", Toast.LENGTH_LONG).show()
                                val intent = Intent(context, com.alone.MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                    putExtra("FORCE_AUTH", true)
                                }
                                context.startActivity(intent)
                                activity?.finishAffinity()
                            } else {
                                errorMessage = res.exceptionOrNull()?.message ?: "Failed to delete account"
                            }
                        }
                    },
                    enabled = isEmailMatch && !isDeleting,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = logoutRed,
                        disabledContainerColor = Color(0xFF3B1F22)
                    )
                ) {
                    Text(
                        "Delete Everything",
                        color = if (isEmailMatch) Color.White else Color(0xFF334155).copy(alpha = 0.5f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAccountDialog = false },
                    enabled = !isDeleting
                ) {
                    Text("Cancel", color = primaryText)
                }
            },
            containerColor = Color(0xFFF8FAFC),
            shape = RoundedCornerShape(16.dp)
        )
    }
}
