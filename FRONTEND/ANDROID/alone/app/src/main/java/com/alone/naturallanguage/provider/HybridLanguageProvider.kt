package com.alone.naturallanguage.provider

import com.alone.naturallanguage.models.ActionPlan
import com.alone.naturallanguage.models.ActionResult
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.IntentCategory
import com.alone.naturallanguage.models.UserIntent

/**
 * Hybrid Language Provider for ALONE.
 * Evaluates local fast-path rules first (zero latency for device queries and common actions),
 * and only delegates open-ended inquiries to the remote cloud language provider.
 */
class HybridLanguageProvider(
    private val localProvider: LocalRuleLanguageProvider = LocalRuleLanguageProvider(),
    private val remoteProvider: RemoteLanguageProvider = RemoteLanguageProvider()
) : LanguageModelProvider {

    override suspend fun understand(text: String, context: ConversationContext): UserIntent {
        val localIntent = localProvider.understand(text, context)

        // If local intent clearly identified the action or query, return immediately
        if (localIntent.category != IntentCategory.UNKNOWN && localIntent.category != IntentCategory.QUESTION) {
            return localIntent
        }

        // For open-ended questions, try remote provider if available
        return try {
            remoteProvider.understand(text, context)
        } catch (e: Exception) {
            localIntent
        }
    }

    override suspend fun plan(intent: UserIntent, context: ConversationContext): ActionPlan {
        return localProvider.plan(intent, context)
    }

    override suspend fun generateResponse(
        request: String,
        result: ActionResult,
        context: ConversationContext
    ): String {
        return localProvider.generateResponse(request, result, context)
    }
}
