package com.alone.chat

import androidx.compose.runtime.Composable
import com.alone.assistant.digital.AloneNeuralCoreScreen

@Composable
fun AloneChatScreen(
    controller: ChatController,
    onOpenPermissions: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {
    AloneNeuralCoreScreen(
        autoStartListening = false,
        startExpandedTerminal = true,
        onNavigateBack = onNavigateBack
    )
}
