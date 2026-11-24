package com.alone.naturallanguage

import com.alone.naturallanguage.models.ActionPlan
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.UserIntent
import com.alone.naturallanguage.provider.LanguageModelProvider
import com.alone.voice.VoiceLogger

/**
 * Creates step-by-step ActionPlans for validated user intents.
 */
class ActionPlanner(
    private val languageProvider: LanguageModelProvider
) {

    suspend fun createPlan(
        intent: UserIntent,
        context: ConversationContext
    ): ActionPlan {
        VoiceLogger.agent("Creating ActionPlan for goal: \"${intent.originalText}\"")
        val plan = languageProvider.plan(intent, context)
        VoiceLogger.agent("Plan created with ${plan.steps.size} steps.")
        return plan
    }
}
