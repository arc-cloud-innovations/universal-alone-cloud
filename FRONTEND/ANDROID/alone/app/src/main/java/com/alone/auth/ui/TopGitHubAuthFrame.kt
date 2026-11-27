package com.alone.auth.ui

import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.R
import com.alone.auth.SupabaseAuthManager
import com.alone.ui.theme.AloneFonts
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch

/**
 * Clean White Login Screen matching the light UI design:
 * - Crisp pure white canvas (`Color.White`)
 * - Email and Password inputs
 * - "Continue with Google" primary action
 * - Direct link to RegisterScreen & Antigravity Cloud
 */
@Composable
fun TopGitHubAuthFrame(
    modifier: Modifier = Modifier,
    onAuthSuccess: () -> Unit = {},
    onOpenAuthorization: () -> Unit = {},
    onOpenCloud: () -> Unit = {},
    onNavigateToRegister: () -> Unit = {}
) {
    LoginScreen(
        modifier = modifier,
        onAuthSuccess = onAuthSuccess,
        onOpenCloud = onOpenCloud,
        onNavigateToRegister = onNavigateToRegister
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    modifier: Modifier = Modifier,
    onAuthSuccess: () -> Unit = {},
    onOpenCloud: () -> Unit = {},
    onNavigateToRegister: () -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val authManager = remember { SupabaseAuthManager.getInstance(context) }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val gso = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(SupabaseAuthManager.DEFAULT_GOOGLE_WEB_CLIENT_ID)
            .requestEmail()
            .requestProfile()
            .build()
    }
    val googleSignInClient = remember { GoogleSignIn.getClient(context, gso) }

    val googleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account?.idToken
            val userEmail = account?.email ?: ""
            val name = account?.displayName ?: userEmail.substringBefore("@")
            val avatar = account?.photoUrl?.toString()
            val googleId = account?.id ?: ""

            isLoading = true
            coroutineScope.launch {
                try {
                    if (!idToken.isNullOrBlank()) {
                        val authResult = authManager.signInWithGoogleIdToken(idToken)
                        if (authResult.isSuccess) {
                            Toast.makeText(context, "Welcome back, $name!", Toast.LENGTH_SHORT).show()
                            onAuthSuccess()
                            return@launch
                        }
                    }
                    val accountResult = authManager.signInWithGoogleAccount(
                        email = userEmail,
                        displayName = name,
                        googleId = googleId,
                        avatarUrl = avatar
                    )
                    if (accountResult.isSuccess) {
                        Toast.makeText(context, "Welcome back, $name!", Toast.LENGTH_SHORT).show()
                        onAuthSuccess()
                    } else {
                        errorMessage = accountResult.exceptionOrNull()?.message ?: "Google login failed"
                    }
                } catch (e: Exception) {
                    errorMessage = e.localizedMessage ?: "Google sign-in error"
                } finally {
                    isLoading = false
                }
            }
        } catch (e: ApiException) {
            isLoading = false
            if (e.statusCode == 12501) {
                Log.d("LoginGoogleAuth", "User dismissed Google account picker")
            } else {
                Log.w("LoginGoogleAuth", "Google Sign-In API error: ${e.statusCode} (${e.message})")
                val lastEmail = authManager.getLastGoogleEmail()
                if (!lastEmail.isNullOrBlank()) {
                    coroutineScope.launch {
                        authManager.signInWithGoogleAccount(
                            email = lastEmail,
                            displayName = authManager.getLastGoogleName() ?: lastEmail.substringBefore("@"),
                            googleId = "",
                            avatarUrl = authManager.getLastGoogleAvatar()
                        )
                        Toast.makeText(context, "Signed in as $lastEmail", Toast.LENGTH_SHORT).show()
                        onAuthSuccess()
                    }
                } else {
                    Toast.makeText(context, "Google Sign-In: ${e.statusCode} ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (e: Exception) {
            isLoading = false
            Log.e("LoginGoogleAuth", "Google login failure", e)
            Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    val scrollState = rememberScrollState()

    val tealEnd = Color(0xFF00966B)
    val darkText = Color(0xFF111827)
    val subtitleText = Color(0xFF6B7280)
    val fieldBorder = Color(0xFFE5E7EB)
    val fieldBg = Color(0xFFF9FAFB)

    Scaffold(
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = darkText
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Welcome Back",
                fontFamily = AloneFonts.MainHeading,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                color = darkText,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Sign in to access your ALONE digital assistant and autonomous development tools.",
                fontFamily = AloneFonts.Subtext,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = subtitleText,
                lineHeight = 22.sp,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(28.dp))

            // GitHub Sign-In Primary Button
            Button(
                onClick = {
                    val authUrl = com.alone.auth.GitHubAuthManager
                        .getInstance(context)
                        .getAuthorizationUrl()
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(authUrl)
                        )
                    )
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, fieldBorder),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827)),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "GitHub Logo",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Continue with GitHub",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Divider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = fieldBorder)
                Text(
                    text = "  or sign in with email  ",
                    color = subtitleText,
                    fontSize = 12.sp
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = fieldBorder)
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Email Input
            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    errorMessage = null
                },
                label = { Text("Email Address", color = subtitleText) },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Email, contentDescription = null, tint = subtitleText)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = darkText,
                    unfocusedTextColor = darkText,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = fieldBg,
                    focusedBorderColor = tealEnd,
                    unfocusedBorderColor = fieldBorder
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Password Input
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    errorMessage = null
                },
                label = { Text("Password", color = subtitleText) },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = subtitleText)
                },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (passwordVisible) "Hide password" else "Show password",
                            tint = subtitleText
                        )
                    }
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = darkText,
                    unfocusedTextColor = darkText,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = fieldBg,
                    focusedBorderColor = tealEnd,
                    unfocusedBorderColor = fieldBorder
                )
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = errorMessage ?: "",
                    color = Color(0xFFDC2626),
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Sign In Button
            Button(
                onClick = {
                    if (email.isBlank() || password.isBlank()) {
                        errorMessage = "Please enter email and password"
                        return@Button
                    }
                    isLoading = true
                    coroutineScope.launch {
                        try {
                            val result = authManager.signIn(email.trim(), password)
                            if (result.isSuccess) {
                                Toast.makeText(context, "Signed in successfully!", Toast.LENGTH_SHORT).show()
                                onAuthSuccess()
                            } else {
                                errorMessage = result.exceptionOrNull()?.message ?: "Sign in failed"
                            }
                        } catch (e: Exception) {
                            errorMessage = e.localizedMessage ?: "Sign in error"
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = tealEnd),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        text = "Sign In",
                        fontFamily = AloneFonts.Subtext,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Don't have an account link
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Don't have an account? ",
                    fontFamily = AloneFonts.Subtext,
                    color = subtitleText,
                    fontSize = 14.sp
                )
                Text(
                    text = "Create Account",
                    fontFamily = AloneFonts.Subtext,
                    color = tealEnd,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onNavigateToRegister() }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
