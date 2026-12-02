package com.alone.naturallanguage.provider

import com.alone.naturallanguage.models.ActionPlan
import com.alone.naturallanguage.models.ActionResult
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.UserIntent

/**
 * Replaceable abstraction for language reasoning, planning, and response generation.
 * Decouples ALONE from any single AI backend (Mistral, Gemini, local models, etc.).
 */
interface LanguageModelProvider {

    /**
     * Analyzes raw human user text with conversation context to produce a structured UserIntent.
     */
    suspend fun understand(
        text: String,
        context: ConversationContext
    ): UserIntent

    /**
     * Generates a step-by-step ActionPlan for an action-oriented intent.
     */
    suspend fun plan(
        intent: UserIntent,
        context: ConversationContext
    ): ActionPlan

    /**
     * Synthesizes a natural, human-like voice response based on execution results.
     */
    suspend fun generateResponse(
        request: String,
        result: ActionResult,
        context: ConversationContext
    ): String
}
