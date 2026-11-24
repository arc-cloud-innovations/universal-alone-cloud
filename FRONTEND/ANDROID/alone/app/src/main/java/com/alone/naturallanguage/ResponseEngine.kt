package com.alone.naturallanguage

import com.alone.naturallanguage.models.ActionResult
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.provider.LanguageModelProvider
import com.alone.voice.VoiceLogger

/**
 * Generates natural human-language responses from execution results and context.
 * Never outputs internal tool names, JSON payloads, or raw status flags.
 */
class ResponseEngine(
    private val languageProvider: LanguageModelProvider
) {

    suspend fun generateResponse(
        userRequest: String,
        result: ActionResult,
        context: ConversationContext
    ): String {
        VoiceLogger.response("Generating response for request: \"$userRequest\" (success=${result.success})")

        val response = languageProvider.generateResponse(userRequest, result, context)
        val sanitized = ResponseStyleManager.sanitizeForSpeech(response)

        VoiceLogger.response("Generated Natural Response: \"$sanitized\"")
        return sanitized
    }
}
