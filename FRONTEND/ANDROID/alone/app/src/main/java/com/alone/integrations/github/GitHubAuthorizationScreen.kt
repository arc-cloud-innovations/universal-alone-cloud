package com.alone.integrations.github

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.auth.SupabaseAuthManager
import com.alone.ui.theme.AloneFonts
import kotlinx.coroutines.launch

/**
 * ALONE GitHub Authorization Engine 1.0 Screen.
 * Route: Settings → Integrations → GitHub → Authorization
 * Pure AMOLED Black styling (#000000), Alkatra headers, Bentham body.
 */
@Composable
fun GitHubAuthorizationScreen(
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val authManager = remember { SupabaseAuthManager.getInstance(context) }
    val authorizationManager = remember { GitHubAuthorizationManager.getInstance(context) }

    val currentUser by authManager.currentUserState.collectAsState()
    val status by authorizationManager.statusState.collectAsState()
    val isLoading by authorizationManager.isLoading.collectAsState()
    val errorMessage by authorizationManager.errorMessage.collectAsState()
    var showConnectDialog by remember { mutableStateOf(false) }
    var patInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        authorizationManager.refreshStatus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF13131A))
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = "GitHub Authorization",
                        fontFamily = AloneFonts.Alkatra,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "App Installation & Repository Control",
                        fontFamily = AloneFonts.Bentham,
                        fontSize = 13.sp,
                        color = Color(0xFF9E9E9E)
                    )
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = Color(0xFFA855F7),
                    trackColor = Color(0xFF1C1C26)
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (errorMessage != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0x33EF4444))
                ) {
                    Text(
                        text = errorMessage ?: "",
                        fontFamily = AloneFonts.Bentham,
                        fontSize = 12.sp,
                        color = Color(0xFFFCA5A5),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Section 1: Separate GitHub Authenticated Identity (from Supabase github_connections)
                item {
                    val ghProfile = status?.userProfile
                    Text(
                        text = "GITHUB ACCOUNT",
                        fontFamily = AloneFonts.Alkatra,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFA855F7)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF13131A)),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (ghProfile != null) Color(0x33A855F7) else Color(0xFF2A2A38)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1F1F2C)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "GitHub User",
                                    tint = if (ghProfile != null) Color(0xFFA855F7) else Color(0xFF9E9E9E)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ghProfile?.fullName?.takeIf { it.isNotBlank() }
                                        ?: "Not Connected",
                                    fontFamily = AloneFonts.Alkatra,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (ghProfile != null) {
                                        ghProfile.email.ifBlank { "Saved in Supabase" }
                                    } else {
                                        "Tap Connect to link your GitHub account"
                                    },
                                    fontFamily = AloneFonts.Bentham,
                                    fontSize = 12.sp,
                                    color = Color(0xFF9E9E9E)
                                )
                            }
                            TextButton(onClick = {
                                coroutineScope.launch {
                                    val ghAuth = com.alone.auth.GitHubAuthManager.getInstance(context)
                                    val linkResult = ghAuth.getLinkAuthorizationUrl()
                                    if (linkResult.isSuccess) {
                                        val authUrl = linkResult.getOrThrow()
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                android.net.Uri.parse(authUrl)
                                            )
                                        )
                                    } else {
                                        // Supabase manual linking is disabled on this project; use direct GitHub token connect
                                        showConnectDialog = true
                                    }
                                }
                            }) {
                                Text(
                                    text = if (ghProfile != null) "Switch" else "Connect",
                                    color = Color(0xFFA855F7),
                                    fontFamily = AloneFonts.Alkatra,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Section 2: GitHub App Installation Status
                item {
                    Text(
                        text = "GITHUB APP AUTHORIZATION",
                        fontFamily = AloneFonts.Alkatra,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFA855F7)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    val hasInstallation = status?.hasInstallation == true
                    val installations = status?.installations ?: emptyList()

                    if (!hasInstallation) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF13131A)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2A2A38))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Not Authorized",
                                    tint = Color(0xFF9E9E9E),
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No GitHub App Installed",
                                    fontFamily = AloneFonts.Alkatra,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Authorize the official ALONE GitHub App to select repositories and manage access securely.",
                                    fontFamily = AloneFonts.Bentham,
                                    fontSize = 12.sp,
                                    color = Color(0xFF9E9E9E),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            val res = authorizationManager.startAuthorizationFlow()
                                            if (res.isSuccess) {
                                                val installUrl = res.getOrThrow()
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(installUrl))
                                                context.startActivity(intent)
                                            } else {
                                                Toast.makeText(context, "Error: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Authorize GitHub App",
                                        fontFamily = AloneFonts.Alkatra,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    } else {
                        // Display active installations
                        installations.forEach { inst ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF13131A)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = Color(0xFF22C55E),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = inst.accountLogin,
                                                fontFamily = AloneFonts.Alkatra,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        Surface(
                                            color = Color(0x3322C55E),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = inst.status,
                                                fontFamily = AloneFonts.Alkatra,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF22C55E),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Text(
                                        text = "Account Type: ${inst.accountType} | Installation ID: ${inst.installationId}",
                                        fontFamily = AloneFonts.Bentham,
                                        fontSize = 12.sp,
                                        color = Color(0xFF9E9E9E)
                                    )
                                    Text(
                                        text = "Repository Selection: ${inst.repositorySelection.replaceFirstChar { it.uppercase() }}",
                                        fontFamily = AloneFonts.Bentham,
                                        fontSize = 12.sp,
                                        color = Color(0xFF9E9E9E)
                                    )

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    val res = authorizationManager.startAuthorizationFlow()
                                                    if (res.isSuccess) {
                                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(res.getOrThrow()))
                                                        context.startActivity(intent)
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA855F7))
                                        ) {
                                            Text(
                                                text = "Add Repos",
                                                fontFamily = AloneFonts.Alkatra,
                                                fontSize = 12.sp,
                                                color = Color(0xFFA855F7)
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    authorizationManager.refreshRepositories(inst.installationId)
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3B82F6))
                                        ) {
                                            Text(
                                                text = "Sync Repos",
                                                fontFamily = AloneFonts.Alkatra,
                                                fontSize = 12.sp,
                                                color = Color(0xFF60A5FA)
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    authorizationManager.revokeInstallation(inst.installationId)
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x55EF4444))
                                        ) {
                                            Text(
                                                text = "Revoke",
                                                fontFamily = AloneFonts.Alkatra,
                                                fontSize = 12.sp,
                                                color = Color(0xFFF87171)
                                            )
                                        }
                                    }

                                    // SSH Key setup
                                    Spacer(modifier = Modifier.height(10.dp))
                                    var sshStatus by remember { mutableStateOf("") }
                                    var sshLoading by remember { mutableStateOf(false) }
                                    LaunchedEffect(inst.installationId) {
                                        val existing = authorizationManager.api.getGitHubSshKeyStatus()
                                        if (!existing.isNullOrBlank()) {
                                            sshStatus = existing
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                sshLoading = true
                                                sshStatus = "Setting up SSH key…"
                                                val res = authorizationManager.api.setupGitHubSshKey("ALONE Cloud Engine")
                                                sshLoading = false
                                                if (res.isSuccess) {
                                                    sshStatus = "✓ SSH key registered on GitHub"
                                                    Toast.makeText(context, "SSH key registered!", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    sshStatus = "✗ ${res.exceptionOrNull()?.message}"
                                                    Toast.makeText(context, "SSH setup failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                        enabled = !sshLoading,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.6f))
                                    ) {
                                        if (sshLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = Color(0xFF22C55E)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Key,
                                                contentDescription = null,
                                                tint = Color(0xFF22C55E),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Text(
                                            text = "Setup SSH Key",
                                            fontFamily = AloneFonts.Alkatra,
                                            fontSize = 12.sp,
                                            color = Color(0xFF22C55E)
                                        )
                                    }
                                    if (sshStatus.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = sshStatus,
                                            fontFamily = AloneFonts.Bentham,
                                            fontSize = 11.sp,
                                            color = if (sshStatus.startsWith("✓")) Color(0xFF22C55E) else Color(0xFFF87171)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }

                // Section 3: Accessible Repositories
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "AUTHORIZED REPOSITORIES (${status?.totalRepositories ?: 0})",
                            fontFamily = AloneFonts.Alkatra,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFA855F7)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                val allRepos = status?.installations?.flatMap { it.repositories } ?: emptyList()
                if (allRepos.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF13131A))
                        ) {
                            Text(
                                text = "No repositories authorized yet. Tap 'Authorize GitHub App' or 'Add Repos' to grant access.",
                                fontFamily = AloneFonts.Bentham,
                                fontSize = 12.sp,
                                color = Color(0xFF757575),
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(allRepos) { repo ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF13131A)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF262636))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (repo.isPrivate) Icons.Default.Lock else Icons.Default.Share,
                                    contentDescription = null,
                                    tint = if (repo.isPrivate) Color(0xFFF59E0B) else Color(0xFF60A5FA),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = repo.fullName,
                                        fontFamily = AloneFonts.Alkatra,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Branch: ${repo.defaultBranch} • ${if (repo.isPrivate) "Private" else "Public"}",
                                        fontFamily = AloneFonts.Bentham,
                                        fontSize = 11.sp,
                                        color = Color(0xFF9E9E9E)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConnectDialog) {
        AlertDialog(
            onDismissRequest = { showConnectDialog = false },
            containerColor = Color(0xFF13131A),
            title = {
                Text(
                    text = "Connect GitHub Account",
                    fontFamily = AloneFonts.Alkatra,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Enter a GitHub Personal Access Token (repo, read:user) to link your GitHub account and sync repositories to Supabase.",
                        fontFamily = AloneFonts.Bentham,
                        fontSize = 13.sp,
                        color = Color(0xFF9E9E9E)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = patInput,
                        onValueChange = { patInput = it },
                        label = { Text("GitHub Token (ghp_...)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFA855F7),
                            unfocusedBorderColor = Color(0xFF2A2A38)
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val token = patInput.trim()
                        showConnectDialog = false
                        coroutineScope.launch {
                            authorizationManager.connectWithToken(token)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7))
                ) {
                    Text("Connect & Sync", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConnectDialog = false }) {
                    Text("Cancel", color = Color(0xFF9E9E9E))
                }
            }
        )
    }
}
