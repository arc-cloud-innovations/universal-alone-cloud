package com.alone.settings.ui.screens

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.alone.auth.SupabaseAuthManager
import com.alone.settings.AloneSettingsViewModel
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import com.alone.ui.theme.AloneFonts
import kotlinx.coroutines.launch

/**
 * Modern Streamlined Settings Screen for ALONE.
 *
 * Exclusively displays the 6 requested options:
 * 1. Profile
 * 2. ALONE Assistant setting option
 * 3. ALONE Automation setting option
 * 4. Permissions settings option
 * 5. Log out
 * 6. Delete Account
 *
 * Redesigned with a modern high-contrast Dark Glassmorphism UI style.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AloneSettingsHomeScreen(
    viewModel: AloneSettingsViewModel,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    // State bindings
    val userProfile by viewModel.userProfile.collectAsState()

    // Dialog & Sheet States
    var showProfileSheet by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val activity = context as? Activity

    // High-contrast Dark Luxury Glassmorphism Palette
    val bgColor = Color(0xFF09080A)
    val cardBg = Color(0xFF13131A)
    val borderColor = Color(0xFF232330)
    val primaryText = Color.White
    val secondaryText = Color(0xFF94A3B8)
    val accentCyan = Color(0xFF00E5FF)
    val logoutRed = Color(0xFFFF3B30)

    BackHandler {
        activity?.finish()
    }

    Scaffold(
        containerColor = bgColor,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0xFF13131A), CircleShape)
                        .border(BorderStroke(1.2.dp, Color(0xFF232330)), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = { activity?.finish() },
                        modifier = Modifier.size(42.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.ArrowLeft,
                            tint = Color.White,
                            size = 18.dp
                        )
                    }
                }

                Text(
                    text = "Settings",
                    fontFamily = AloneFonts.Serif,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0xFF13131A), CircleShape)
                        .border(BorderStroke(1.2.dp, Color(0xFF232330)), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = { showAboutDialog = true },
                        modifier = Modifier.size(42.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Info,
                            tint = Color.White,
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
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            // Main Settings Section Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, borderColor)
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    // 1. Profile
                    DarkSettingRow(
                        flaticon = FlaticonIcons.User,
                        title = "Profile",
                        subtitle = userProfile.email.ifBlank { "Personal account and identity" },
                        onClick = { showProfileSheet = true }
                    )

                    SettingsDivider()

                    // 2. ALONE Assistant setting option
                    DarkSettingRow(
                        flaticon = FlaticonIcons.Sparkles,
                        title = "ALONE Assistant setting",
                        subtitle = "Hands-free voice triggers and digital companion",
                        accentTint = Color(0xFF7C4DFF),
                        onClick = { onNavigate("assistant") }
                    )

                    SettingsDivider()

                    // 3. ALONE Automation setting option
                    DarkSettingRow(
                        flaticon = FlaticonIcons.Code,
                        title = "ALONE Automation setting",
                        subtitle = "Direct Google Antigravity bridge & coding runtime",
                        accentTint = accentCyan,
                        onClick = { onNavigate("automation") }
                    )

                    SettingsDivider()

                    // 4. GitHub Integration option
                    DarkSettingRow(
                        flaticon = FlaticonIcons.Code,
                        title = "GitHub",
                        subtitle = "Connect GitHub account & select active repository",
                        accentTint = Color(0xFFE2E8F0),
                        onClick = { onNavigate("github") }
                    )

                    SettingsDivider()

                    // 5. Antigravity CLI & Signed Account
                    DarkSettingRow(
                        flaticon = FlaticonIcons.Sparkles,
                        title = "Antigravity Settings",
                        subtitle = "Antigravity CLI v1.5.17 • Signed Account & Bridge",
                        accentTint = Color(0xFF38BDF8),
                        onClick = { onNavigate("antigravity_settings") }
                    )

                    SettingsDivider()

                    // 4. Permissions settings option
                    DarkSettingRow(
                        flaticon = FlaticonIcons.ShieldCheck,
                        title = "Permissions settings",
                        subtitle = "Microphone, system overlays & background access",
                        accentTint = Color(0xFF10B981),
                        onClick = { onNavigate("permissions") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Account & Destructive Section Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, borderColor)
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    // 5. Log out
                    DarkSettingRow(
                        flaticon = FlaticonIcons.SignOut,
                        title = "Log out",
                        subtitle = "End your current ALONE account session",
                        titleColor = logoutRed,
                        accentTint = logoutRed,
                        isDestructive = true,
                        onClick = { showLogoutConfirmDialog = true }
                    )

                    SettingsDivider()

                    // 6. Delete Account
                    DarkSettingRow(
                        flaticon = FlaticonIcons.Trash,
                        title = "Delete Account",
                        subtitle = "Permanently delete account, connections & all data",
                        titleColor = logoutRed,
                        accentTint = logoutRed,
                        isDestructive = true,
                        onClick = { showDeleteAccountDialog = true }
                    )
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }

    // ==========================================
    // DIALOGS & BOTTOM SHEETS
    // ==========================================

    // 1. Profile Sheet
    if (showProfileSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false },
            containerColor = Color(0xFF13131A),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            var editingName by remember { mutableStateOf(userProfile.fullName) }
            var isSaving by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E1E28))
                        .border(1.5.dp, accentCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = (userProfile.fullName.takeIf { it.isNotBlank() } ?: userProfile.email)
                            .take(1).uppercase(),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = userProfile.email.ifBlank { "arcpltcompany10@gmail.com" },
                    fontSize = 15.sp,
                    color = secondaryText
                )

                Spacer(modifier = Modifier.height(20.dp))

                OutlinedTextField(
                    value = editingName,
                    onValueChange = { editingName = it },
                    label = { Text("Display Name", color = secondaryText) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accentCyan,
                        unfocusedBorderColor = borderColor
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Plan Tier", fontSize = 14.sp, color = secondaryText)
                    Text(
                        userProfile.subscriptionTier.ifBlank { "Enterprise Pro" },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentCyan
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        isSaving = true
                        coroutineScope.launch {
                            val auth = SupabaseAuthManager.getInstance(context)
                            val res = auth.updateUserProfile(editingName)
                            isSaving = false
                            if (res.isSuccess) {
                                viewModel.fetchSupabaseUserData()
                                Toast.makeText(context, "Profile updated successfully", Toast.LENGTH_SHORT).show()
                                showProfileSheet = false
                            } else {
                                Toast.makeText(context, "Update failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentCyan)
                ) {
                    Text(
                        if (isSaving) "Saving..." else "Save Changes",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // About Info Dialog
    if (showAboutDialog) {
        Dialog(onDismissRequest = { showAboutDialog = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF13131A),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth(0.92f)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text("ALONE Digital Assistant", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Version 2.5.0 (Google Antigravity Core)", fontSize = 13.sp, color = accentCyan)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        "Autonomous on-device digital intelligence platform with direct Antigravity CLI integration, voice neural core, and real-time development execution.",
                        fontSize = 13.5.sp,
                        color = Color(0xFFCBD5E1),
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Button(
                        onClick = { showAboutDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accentCyan)
                    ) {
                        Text("Close", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Log out Confirmation Dialog
    if (showLogoutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmDialog = false },
            title = { Text("Log out", fontFamily = AloneFonts.Serif, fontWeight = FontWeight.Bold, color = Color.White) },
            text = { Text("Are you sure you want to log out? Your local preferences and cloud session will be cleared.", color = secondaryText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirmDialog = false
                        coroutineScope.launch {
                            try {
                                SupabaseAuthManager.getInstance(context).signOut()
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                            viewModel.fetchSupabaseUserData()
                            Toast.makeText(context, "Logged out successfully", Toast.LENGTH_SHORT).show()
                            val intent = Intent(context, com.alone.MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                putExtra("FORCE_AUTH", true)
                            }
                            context.startActivity(intent)
                            activity?.finishAffinity()
                        }
                    }
                ) {
                    Text("Log out", color = logoutRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirmDialog = false }) {
                    Text("Cancel", color = Color.White)
                }
            },
            containerColor = Color(0xFF13131A),
            shape = RoundedCornerShape(16.dp)
        )
    }

    // Delete Account Confirmation Dialog
    if (showDeleteAccountDialog) {
        var enteredEmail by remember { mutableStateOf("") }
        var isDeleting by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        val targetEmail = userProfile.email.trim()
        val isEmailMatch = enteredEmail.trim().equals(targetEmail, ignoreCase = true) && targetEmail.isNotEmpty()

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
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "This will permanently purge your user profile, connections, authorized repositories, device enrollments, cloud tasks, conversation history, and memories.",
                                color = Color(0xFFFFA198),
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Type your Sign In email below to confirm deletion:",
                        fontSize = 13.sp,
                        color = Color.White
                    )

                    if (targetEmail.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = targetEmail,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentCyan
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = enteredEmail,
                        onValueChange = { 
                            enteredEmail = it
                            errorMessage = null
                        },
                        placeholder = { Text("Enter your account email", color = Color(0xFF64748B)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = logoutRed,
                            unfocusedBorderColor = borderColor
                        )
                    )

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = errorMessage ?: "",
                            color = logoutRed,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeleting = true
                        coroutineScope.launch {
                            val auth = SupabaseAuthManager.getInstance(context)
                            val res = auth.deleteAccountAndAllData(userProfile.email)
                            isDeleting = false
                            if (res.isSuccess) {
                                showDeleteAccountDialog = false
                                Toast.makeText(context, "Account permanently deleted", Toast.LENGTH_LONG).show()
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = logoutRed,
                        disabledContainerColor = Color(0xFF3B1F22)
                    )
                ) {
                    Text("Delete Everything", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAccountDialog = false },
                    enabled = !isDeleting
                ) {
                    Text("Cancel", color = Color.White)
                }
            },
            containerColor = Color(0xFF13131A),
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun DarkSettingRow(
    flaticon: String,
    title: String,
    subtitle: String,
    accentTint: Color = Color.White,
    titleColor: Color = Color.White,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            })
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(
                    if (isDestructive) Color(0x33FF3B30) else Color(0xFF1A1A24),
                    CircleShape
                )
                .border(
                    BorderStroke(1.dp, if (isDestructive) Color(0x66FF3B30) else Color(0xFF2A2A3A)),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Flaticon(
                icon = flaticon,
                tint = accentTint,
                size = 18.dp
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = if (isDestructive) Color(0xFFFF6961) else Color(0xFF94A3B8),
                lineHeight = 16.sp
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = if (isDestructive) Color(0x66FF3B30) else Color(0xFF475569),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = Color(0xFF1E1E28),
        thickness = 0.8.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}
