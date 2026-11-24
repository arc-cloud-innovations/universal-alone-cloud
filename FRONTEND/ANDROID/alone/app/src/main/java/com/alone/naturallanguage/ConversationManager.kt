package com.alone.naturallanguage

import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.DialogueTurn
import com.alone.naturallanguage.models.UserIntent
import com.alone.voice.VoiceLogger

/**
 * Manages user-assistant multi-turn dialogues and short-term memory windows.
 */
class ConversationManager(
    val contextManager: ContextManager = ContextManager()
) {

    fun recordUserTurn(text: String, intent: UserIntent? = null) {
        VoiceLogger.context("Turn: USER -> \"$text\"")
        contextManager.context.recordTurn("USER", text, intent)
    }

    fun recordAssistantTurn(text: String) {
        VoiceLogger.context("Turn: ASSISTANT -> \"$text\"")
        contextManager.context.recordTurn("ASSISTANT", text)
    }

    fun getRecentHistory(): List<DialogueTurn> {
        return contextManager.context.getHistory()
    }

    fun clearSession() {
        VoiceLogger.context("Clearing conversation context.")
        contextManager.context.clear()
    }
}
