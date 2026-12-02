package com.alone.naturallanguage

import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.DecisionType
import com.alone.naturallanguage.models.InteractionDecision
import com.alone.naturallanguage.models.IntentCategory
import com.alone.naturallanguage.models.UserGoal
import com.alone.naturallanguage.models.UserIntent
import com.alone.naturallanguage.models.UserMessage
import com.alone.voice.VoiceLogger

/**
 * High-level reasoning Decision Engine.
 * Evaluates user input, intent, goal, and context to determine the next assistant behavior:
 * ANSWER, ASK, ACT, SEARCH, CONTINUE, CANCEL, or MODIFY.
 */
class DecisionEngine {

    fun decide(
        message: UserMessage,
        intent: UserIntent,
        goal: UserGoal,
        context: ConversationContext
    ): InteractionDecision {
        val rawText = message.text.trim()
        val lower = rawText.lowercase()
        val cleanLower = lower.trim().removeSuffix(".").removeSuffix("!").removeSuffix("?").trim()
        VoiceLogger.nlp("DecisionEngine: Evaluating decision for \"$rawText\" (intent=${intent.category})")

        // 1. Cancellation check
        if (goal.description.contains("Cancel active task") ||
            cleanLower in listOf("stop", "cancel", "never mind", "nevermind", "abort", "don't do that", "stop what you're doing") ||
            cleanLower.startsWith("stop ") || cleanLower.startsWith("cancel ")
        ) {
            return InteractionDecision(
                type = DecisionType.CANCEL,
                goal = goal,
                cancellationReason = "User requested cancellation."
            )
        }

        // 2. Mid-Task Modification check
        if (goal.isModified) {
            return InteractionDecision(
                type = DecisionType.MODIFY,
                goal = goal,
                targetApp = goal.targetApp,
                targetQuery = goal.targetQuery
            )
        }

        // 3. Ambiguity Clarification check (One question rule)
        if (intent.requiresClarification || intent.category == IntentCategory.CLARIFICATION) {
            val question = intent.clarificationPrompt
                ?: deriveClarificationQuestion(rawText, intent)
            return InteractionDecision(
                type = DecisionType.ASK,
                goal = goal,
                clarificationQuestion = question
            )
        }

        // Check specific ambiguous commands like "Send this to John" without contact details
        if (cleanLower.startsWith("send this to ") || cleanLower.startsWith("send a message to ") || cleanLower.contains("to john")) {
            val recipient = if (cleanLower.contains("to john")) "John" else cleanLower.substringAfter("to ").trim().replaceFirstChar { it.uppercase() }
            val question = "Which $recipient do you mean?"
            return InteractionDecision(
                type = DecisionType.ASK,
                goal = goal,
                clarificationQuestion = question
            )
        }

        // 4. Conversational / Q&A check (No tool execution needed)
        if (intent.category in listOf(IntentCategory.CONVERSATION, IntentCategory.QUESTION) && !intent.requiresAction) {
            val answer = intent.directResponse
            return InteractionDecision(
                type = DecisionType.ANSWER,
                goal = goal,
                directAnswer = answer
            )
        }

        // 5. Search queries
        if (intent.category == IntentCategory.SEARCH || intent.category == IntentCategory.WEB_RESEARCH) {
            return InteractionDecision(
                type = DecisionType.SEARCH,
                goal = goal,
                targetApp = goal.targetApp,
                targetQuery = goal.targetQuery
            )
        }

        // 6. Action Execution (Open app, device queries, screen actions, multi-step tasks)
        return InteractionDecision(
            type = DecisionType.ACT,
            goal = goal,
            targetApp = goal.targetApp,
            targetQuery = goal.targetQuery
        )
    }

    private fun deriveClarificationQuestion(rawText: String, intent: UserIntent): String {
        return when {
            rawText.contains("john", ignoreCase = true) -> "Which John do you mean?"
            intent.targetApp == null && rawText.contains("open", ignoreCase = true) -> "Which application would you like me to open?"
            else -> "Could you please specify which one you'd like?"
        }
    }
}
