package com.alone.auth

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alone.brain.StoneConfig
import com.alone.chat.ConversationManager
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import com.alone.ui.theme.AloneFonts
import kotlinx.coroutines.launch

private val ScreenBg = Color.White
private val CardBg = Color(0xFFF8FAFC)
private val CardBorderColor = Color(0xFFE2E8F0)
private val PrimaryText = Color(0xFF0A0F1D)
private val SecondaryText = Color(0xFF334155)
private val LogoutRed = Color(0xFFF85149)
private val EmeraldAccent = Color(0xFF3FB950)

@Composable
fun AloneProfileScreen(
    authManager: SupabaseAuthManager,
    conversationManager: ConversationManager? = null,
    onBack: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    // Fast instant load from local cached state
    var currentUser by remember { mutableStateOf(authManager.getCurrentUser()) }
    var planTier by remember { mutableStateOf(authManager.cachedTier) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editedName by remember { mutableStateOf(currentUser?.fullName ?: "") }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }

    // Resolve active AI model details
    val activeModelId = StoneConfig.activeModel
    val (modelTitle, modelSubtitle) = remember(activeModelId) {
        when (activeModelId) {
            StoneConfig.MODEL_STONE_NEXUS -> "Stone Nexus 1.0" to "Cross-Device Autonomous Intelligence"
            StoneConfig.MODEL_CONTROL_STONE -> "Control Stone 1.0" to "Autonomous Device Control Agent"
            StoneConfig.MODEL_STONE_RESEARCH -> "Stone 1.0 Research" to "Deep Research & Reasoning Engine"
            StoneConfig.MODEL_STONE_FAST -> "Stone 1.0 Fast" to "Low-latency Rapid Response Engine"
            else -> "Stone 1.0" to "Foundation Intelligence & Automation Engine"
        }
    }

    // Fast non-blocking background fetch to sync latest profile & plan tier from Supabase
    LaunchedEffect(Unit) {
        val freshUser = authManager.getCurrentUser()
        if (freshUser != null) {
            currentUser = freshUser
        }
        val freshProfile = authManager.fetchProfileFromSupabase()
        if (freshProfile != null) {
            if (freshProfile.tier.isNotBlank()) {
                planTier = freshProfile.tier
            }
            val current = currentUser
            if (current != null && freshProfile.fullName.isNotBlank()) {
                currentUser = current.copy(
                    fullName = freshProfile.fullName,
                    avatarUrl = freshProfile.avatarUrl ?: current.avatarUrl
                )
            }
        }
    }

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
                // Circular Back Button
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF8FAFC))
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

                // Centered "Profile" in Newsreader Serif font
                Text(
                    text = "Profile",
                    fontFamily = AloneFonts.Serif,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Medium,
                    color = PrimaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                // Placeholder box to maintain centered alignment of title
                Box(modifier = Modifier.size(42.dp))
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val user = currentUser

            // --- USER IDENTITY CARD (Avatar, Username, Email, Auth status) ---
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 26.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Profile Image / Avatar
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, CardBorderColor, CircleShape)
                            .background(Color(0xFF238636)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!user?.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = user?.avatarUrl,
                                contentDescription = "Profile Avatar",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(
                                text = (user?.fullName?.take(1)?.uppercase()) ?: "A",
                                color = Color(0xFFF8FAFC),
                                fontWeight = FontWeight.Bold,
                                fontSize = 38.sp,
                                fontFamily = AloneFonts.Serif
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Username with quick Edit button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = user?.fullName ?: "ALONE User",
                            fontFamily = AloneFonts.Serif,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryText
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF1F5F9))
                                .clickable {
                                    editedName = user?.fullName ?: ""
                                    showEditDialog = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Flaticon(
                                icon = FlaticonIcons.Edit,
                                tint = PrimaryText,
                                size = 13.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Email
                    Text(
                        text = user?.email?.ifBlank { "guest@alone.ai" } ?: "guest@alone.ai",
                        fontFamily = AloneFonts.Sans,
                        fontSize = 13.5.sp,
                        color = SecondaryText
                    )
                }
            }

            // --- SUBSCRIPTION PLAN STATUS CARD ---
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(Color(0xFFF1F5F9), CircleShape)
                            .border(BorderStroke(1.dp, CardBorderColor), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.CreditCard,
                            tint = PrimaryText,
                            size = 19.dp
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Subscription Plan",
                            fontFamily = AloneFonts.Serif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            color = PrimaryText
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$planTier Plan",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 12.5.sp,
                            color = SecondaryText
                        )
                    }
                }
            }

            // --- CURRENT USER USING MODEL CARD ---
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(Color(0xFFF1F5F9), CircleShape)
                            .border(BorderStroke(1.dp, CardBorderColor), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Sparkles,
                            tint = PrimaryText,
                            size = 19.dp
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Current AI Model",
                            fontFamily = AloneFonts.Serif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            color = PrimaryText
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = modelTitle,
                            fontFamily = AloneFonts.Sans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryText
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = modelSubtitle,
                            fontFamily = AloneFonts.Sans,
                            fontSize = 11.5.sp,
                            color = SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // --- SIGN OUT BUTTON ---
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSignOutConfirm = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Flaticon(
                        icon = FlaticonIcons.SignOut,
                        tint = LogoutRed,
                        size = 18.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sign Out of ALONE",
                        fontFamily = AloneFonts.Serif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = LogoutRed
                    )
                }
            }

            // --- DELETE ACCOUNT (DANGER ZONE) ---
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDeleteAccountConfirm = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Flaticon(
                        icon = FlaticonIcons.Trash,
                        tint = LogoutRed,
                        size = 18.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Delete Account & All Data",
                        fontFamily = AloneFonts.Serif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = LogoutRed
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // --- EDIT NAME DIALOG ---
    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = {
                Text(
                    text = "Edit Display Name",
                    fontFamily = AloneFonts.Serif,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryText
                )
            },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryText,
                        unfocusedBorderColor = CardBorderColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newName = editedName.trim()
                        if (newName.isNotEmpty()) {
                            scope.launch {
                                val res = authManager.updateUserProfile(newName)
                                if (res.isSuccess) {
                                    currentUser = res.getOrNull()
                                    Toast.makeText(context, "Profile updated", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Update failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                            showEditDialog = false
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryText)
                ) {
                    Text("Save", color = Color(0xFF0A0F1D), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel", color = SecondaryText)
                }
            },
            containerColor = ScreenBg
        )
    }

    // --- SIGN OUT CONFIRMATION DIALOG ---
    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = {
                Text(
                    text = "Sign Out",
                    fontFamily = AloneFonts.Serif,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryText
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to sign out of your ALONE account session?",
                    fontFamily = AloneFonts.Sans,
                    color = SecondaryText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed)
                ) {
                    Text("Sign Out", color = Color(0xFF0A0F1D), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancel", color = PrimaryText)
                }
            },
            containerColor = ScreenBg
        )
    }

    // --- DELETE ACCOUNT CONFIRMATION DIALOG ---
    if (showDeleteAccountConfirm) {
        var confirmEmailInput by remember { mutableStateOf("") }
        var isProcessingDelete by remember { mutableStateOf(false) }
        var deleteError by remember { mutableStateOf<String?>(null) }
        val activeEmail = currentUser?.email?.trim() ?: ""
        val canConfirm = confirmEmailInput.trim().equals(activeEmail, ignoreCase = true) && activeEmail.isNotEmpty()

        AlertDialog(
            onDismissRequest = { if (!isProcessingDelete) showDeleteAccountConfirm = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Flaticon(icon = FlaticonIcons.Trash, tint = LogoutRed, size = 20.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Delete Account",
                        fontFamily = AloneFonts.Serif,
                        fontWeight = FontWeight.Bold,
                        color = LogoutRed,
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
                                text = "This will permanently purge your profile, connections, devices, tasks, conversations and memories from Supabase.",
                                color = Color(0xFFFFA198),
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Enter your Sign In email below to confirm deletion:",
                        fontSize = 13.5.sp,
                        color = PrimaryText,
                        lineHeight = 18.sp
                    )

                    if (activeEmail.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = activeEmail,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF58A6FF)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = confirmEmailInput,
                        onValueChange = { 
                            confirmEmailInput = it
                            deleteError = null
                        },
                        placeholder = { Text(activeEmail.ifEmpty { "user@example.com" }, fontSize = 13.sp, color = SecondaryText) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        enabled = !isProcessingDelete,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (canConfirm) LogoutRed else PrimaryText,
                            unfocusedBorderColor = CardBorderColor,
                            focusedTextColor = PrimaryText,
                            unfocusedTextColor = PrimaryText
                        )
                    )

                    if (deleteError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = deleteError ?: "",
                            color = LogoutRed,
                            fontSize = 12.sp
                        )
                    }

                    if (isProcessingDelete) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LogoutRed
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Deleting account and all data...", fontSize = 12.5.sp, color = SecondaryText)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isProcessingDelete = true
                        deleteError = null
                        scope.launch {
                            val res = authManager.deleteAccountAndAllData(confirmEmailInput.trim())
                            isProcessingDelete = false
                            if (res.isSuccess) {
                                showDeleteAccountConfirm = false
                                Toast.makeText(context, "Account permanently deleted", Toast.LENGTH_LONG).show()
                                onSignOut()
                            } else {
                                deleteError = res.exceptionOrNull()?.message ?: "Failed to delete account"
                            }
                        }
                    },
                    enabled = canConfirm && !isProcessingDelete,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LogoutRed,
                        disabledContainerColor = Color(0xFF3B1F22)
                    )
                ) {
                    Text(
                        "Delete Everything",
                        color = if (canConfirm) Color.White else Color(0xFF64748B),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAccountConfirm = false },
                    enabled = !isProcessingDelete
                ) {
                    Text("Cancel", color = PrimaryText)
                }
            },
            containerColor = ScreenBg
        )
    }
}
