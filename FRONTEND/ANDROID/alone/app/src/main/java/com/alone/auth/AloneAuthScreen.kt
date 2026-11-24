package com.alone.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun AloneAuthScreen(
    authManager: com.alone.auth.SupabaseAuthManager,
    onAuthSuccess: () -> Unit = {}
) {
    // Empty full-screen frame
    Box(modifier = Modifier.fillMaxSize())
}
