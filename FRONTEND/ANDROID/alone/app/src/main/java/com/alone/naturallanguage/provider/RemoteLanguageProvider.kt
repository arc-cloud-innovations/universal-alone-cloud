package com.alone.naturallanguage.provider

import com.alone.brain.MistralClient
import com.alone.naturallanguage.models.*
import com.alone.voice.VoiceLogger
import org.json.JSONObject

/**
 * Cloud LLM implementation of LanguageModelProvider.
 * Queries configured cloud AI APIs using structured output schemas.
 */
class RemoteLanguageProvider(
    private val client: MistralClient = MistralClient()
) : LanguageModelProvider {

    override suspend fun understand(text: String, context: ConversationContext): UserIntent {
        VoiceLogger.nlp("RemoteLanguageProvider parsing: \"$text\"")

        return try {
            val structured = client.queryIntent(text)
            mapStructuredToUserIntent(structured, text)
        } catch (e: Exception) {
            VoiceLogger.error("NLP", "RemoteLanguageProvider failed, falling back to local: ${e.message}")
            LocalRuleLanguageProvider().understand(text, context)
        }
    }

    private fun mapStructuredToUserIntent(structured: com.alone.brain.StructuredIntent, originalText: String): UserIntent {
        val category = when (structured.intent.uppercase()) {
            "OPEN_APPLICATION" -> IntentCategory.OPEN_APP
            "CLOSE_APPLICATION" -> IntentCategory.CLOSE_APP
            "BATTERY_INFO", "TIME_INFO", "SYSTEM_INFO" -> IntentCategory.DEVICE_INFORMATION
            "FLASHLIGHT_CONTROL", "DEVICE_CONTROL" -> IntentCategory.DEVICE_ACTION
            "SEARCH_WEB" -> IntentCategory.SEARCH
            "MEDIA_CONTROL" -> IntentCategory.MEDIA_CONTROL
            "SCREEN_READ", "ANALYZE_SCREEN" -> IntentCategory.SCREEN_INTERACTION
            "ANSWER_QUESTION" -> IntentCategory.QUESTION
            else -> IntentCategory.UNKNOWN
        }

        return UserIntent(
            category = category,
            originalText = originalText,
            targetApp = structured.target,
            targetQuery = structured.target
        )
    }

    override suspend fun plan(intent: UserIntent, context: ConversationContext): ActionPlan {
        return LocalRuleLanguageProvider().plan(intent, context)
    }

    override suspend fun generateResponse(
        request: String,
        result: ActionResult,
        context: ConversationContext
    ): String {
        return LocalRuleLanguageProvider().generateResponse(request, result, context)
    }
    override fun toString(): String = "RemoteLanguageProvider"
}
