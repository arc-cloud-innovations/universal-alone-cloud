package com.alone.naturallanguage

import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.UserIntent
import com.alone.naturallanguage.provider.LanguageModelProvider
import com.alone.voice.VoiceLogger

/**
 * Detects user intent from natural language speech or text input.
 * Never relies on exact string equality. Handles diverse phrasing and speech variations.
 */
class IntentDetector(
    private val languageProvider: LanguageModelProvider
) {

    suspend fun detectIntent(
        text: String,
        context: ConversationContext
    ): UserIntent {
        VoiceLogger.nlp("Detecting intent for: \"$text\"")
        val intent = languageProvider.understand(text, context)
        VoiceLogger.nlp("Detected Category: ${intent.category} (Action required: ${intent.requiresAction})")
        return intent
    }
}
