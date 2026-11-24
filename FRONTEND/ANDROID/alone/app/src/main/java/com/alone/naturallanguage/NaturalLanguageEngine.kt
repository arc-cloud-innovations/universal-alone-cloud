package com.alone.naturallanguage

import com.alone.naturallanguage.models.ActionPlan
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.UserIntent
import com.alone.naturallanguage.provider.HybridLanguageProvider
import com.alone.naturallanguage.provider.LanguageModelProvider
import com.alone.voice.VoiceLogger

sealed class NlpResult {
    data class DirectResponse(val text: String) : NlpResult()
    data class ClarificationNeeded(val question: String) : NlpResult()
    data class ExecutePlan(val plan: ActionPlan, val intent: UserIntent) : NlpResult()
}

/**
 * Main entry point for ALONE Natural Language Understanding and Intent Processing.
 * Integrates context, intent detection, entity extraction, command interpretation, and action planning.
 */
class NaturalLanguageEngine(
    val languageProvider: LanguageModelProvider = HybridLanguageProvider(),
    val conversationManager: ConversationManager = ConversationManager()
) {

    private val intentDetector = IntentDetector(languageProvider)
    private val entityExtractor = EntityExtractor()
    private val commandInterpreter = CommandInterpreter()
    private val actionPlanner = ActionPlanner(languageProvider)
    val responseEngine = ResponseEngine(languageProvider)

    suspend fun processUserRequest(
        userText: String,
        currentApp: String? = null,
        currentScreenPackage: String? = null
    ): NlpResult {
        val trimmed = userText.trim()
        VoiceLogger.nlp("=== Processing User Request: \"$trimmed\" ===")

        val context = conversationManager.contextManager.context

        // 1. Sync screen/app context
        if (!currentApp.isNullOrBlank()) {
            conversationManager.contextManager.updateCurrentApp(currentApp, currentScreenPackage)
        }

        // 2. Detect Intent & Extract Entities
        val rawIntent = intentDetector.detectIntent(trimmed, context)
        val extractedEntities = entityExtractor.extractEntities(trimmed)
        val intent = rawIntent.copy(entities = rawIntent.entities + extractedEntities)

        // Record User Turn in short-term dialogue context
        conversationManager.recordUserTurn(trimmed, intent)

        if (!intent.targetApp.isNullOrBlank()) {
            conversationManager.contextManager.updateCurrentApp(intent.targetApp)
        }
        if (!intent.targetQuery.isNullOrBlank()) {
            context.importantEntities["query"] = intent.targetQuery
        }

        // 3. Interpret Intent
        return when (val interpretation = commandInterpreter.interpret(intent, context)) {
            is InterpretationResult.DirectResponse -> {
                conversationManager.recordAssistantTurn(interpretation.text)
                NlpResult.DirectResponse(interpretation.text)
            }

            is InterpretationResult.ClarificationNeeded -> {
                conversationManager.recordAssistantTurn(interpretation.question)
                NlpResult.ClarificationNeeded(interpretation.question)
            }

            is InterpretationResult.ActionRequired -> {
                val plan = actionPlanner.createPlan(interpretation.intent, context)
                NlpResult.ExecutePlan(plan, interpretation.intent)
            }
        }
    }
}
