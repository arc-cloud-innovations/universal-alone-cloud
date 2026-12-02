package com.alone.naturallanguage

import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.IntentCategory
import com.alone.naturallanguage.models.UserIntent
import com.alone.voice.VoiceLogger

sealed class InterpretationResult {
    data class DirectResponse(val text: String) : InterpretationResult()
    data class ClarificationNeeded(val question: String) : InterpretationResult()
    data class ActionRequired(val intent: UserIntent) : InterpretationResult()
}

/**
 * Interprets user intent to distinguish between conversational dialogue,
 * clarification questions, and actionable tasks.
 */
class CommandInterpreter {

    fun interpret(intent: UserIntent, context: ConversationContext): InterpretationResult {
        VoiceLogger.nlp("Interpreting intent category: ${intent.category}")

        if (intent.requiresClarification || intent.category == IntentCategory.CLARIFICATION) {
            val prompt = intent.clarificationPrompt
                ?: "I found multiple matching options. Which one would you prefer?"
            return InterpretationResult.ClarificationNeeded(prompt)
        }

        if (!intent.requiresAction) {
            val response = intent.directResponse
                ?: "I'm here and ready to help."
            return InterpretationResult.DirectResponse(response)
        }

        return InterpretationResult.ActionRequired(intent)
    }
}
