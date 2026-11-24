package com.alone.naturallanguage

import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.UserGoal
import com.alone.naturallanguage.models.UserIntent
import com.alone.naturallanguage.models.UserMessage
import com.alone.voice.VoiceLogger

/**
 * Resolves high-level user goals from user messages, intent, and dialogue history.
 * Detects task modifications ("Actually..."), repeat commands ("Do that again"),
 * and contextual targets ("No, the first one").
 */
class GoalResolver {

    fun resolveGoal(
        message: UserMessage,
        intent: UserIntent,
        context: ConversationContext
    ): UserGoal {
        val rawText = message.text.trim()
        val lower = rawText.lowercase()
        val cleanLower = lower.trim().removeSuffix(".").removeSuffix("!").removeSuffix("?").trim()
        VoiceLogger.nlp("GoalResolver: Resolving goal for \"$rawText\" with current intent ${intent.category}")

        // 1. Cancellation Goal
        if (isCancellation(cleanLower)) {
            return UserGoal(
                description = "Cancel active task",
                targetApp = context.currentApplication,
                parameters = mapOf("action" to "cancel")
            )
        }

        // 2. Mid-Task User Modification ("Actually, search for old Telugu songs instead", "No, something relaxing")
        if (isModification(cleanLower) && context.currentGoal != null) {
            val previousGoal = context.currentGoal!!
            val modifiedQuery = extractModifiedQuery(rawText) ?: intent.targetQuery ?: rawText
            val newApp = intent.targetApp ?: previousGoal.targetApp ?: context.currentApplication

            val newGoal = UserGoal(
                description = "Search for $modifiedQuery in ${newApp ?: "app"}",
                targetApp = newApp,
                targetQuery = modifiedQuery,
                parameters = previousGoal.parameters + mapOf("query" to modifiedQuery),
                isModified = true,
                originalGoal = previousGoal.description
            )
            VoiceLogger.nlp("GoalResolver: Mid-task modification detected. Updated goal: ${newGoal.description}")
            context.currentGoal = newGoal
            context.lastSearch = modifiedQuery
            context.entities["query"] = modifiedQuery
            return newGoal
        }

        // 3. Contextual Selection / Ordinal Goal ("Play the second one", "No, the first one")
        if (cleanLower.contains("second one") || cleanLower.contains("first one") ||
            cleanLower.contains("second result") || cleanLower.contains("first result") ||
            cleanLower.startsWith("no, the first") || cleanLower.startsWith("no the first")
        ) {
            val selectedItem = context.resolveReference(rawText)
            val app = intent.targetApp ?: context.currentApplication ?: "YouTube"
            val goal = UserGoal(
                description = "Play selected result ($selectedItem) in $app",
                targetApp = app,
                targetQuery = selectedItem,
                parameters = mapOf("target" to (selectedItem ?: ""), "action" to "play_selection")
            )
            context.currentGoal = goal
            return goal
        }

        // 4. Repeat Goal ("Do that again", "Again", "Same thing")
        if (lower.contains("do that again") || lower == "again" || lower == "do it again" || lower.contains("same thing")) {
            val lastAction = context.lastSuccessfulAction ?: context.lastAction ?: "previous task"
            val lastApp = context.currentApplication ?: context.previousApplication
            val goal = UserGoal(
                description = "Repeat $lastAction",
                targetApp = lastApp,
                parameters = mapOf("action" to "repeat", "target" to lastAction)
            )
            return goal
        }

        // 5. Standard Goal from Intent
        val targetApp = intent.targetApp ?: context.currentApplication
        val targetQuery = intent.targetQuery ?: context.entities["query"]
        val goalDescription = when {
            !targetApp.isNullOrBlank() && !targetQuery.isNullOrBlank() ->
                "Open $targetApp and search for $targetQuery"
            !targetApp.isNullOrBlank() -> "Open $targetApp"
            !targetQuery.isNullOrBlank() -> "Search for $targetQuery"
            intent.category.name.startsWith("DEVICE_") -> "Check device ${intent.category.name.lowercase().replace("device_", "")}"
            intent.category.name.startsWith("SCREEN_") -> "Interact with current screen"
            else -> rawText
        }

        val goal = UserGoal(
            description = goalDescription,
            targetApp = targetApp,
            targetQuery = targetQuery,
            parameters = mapOf(
                "intent" to intent.category.name,
                "app" to targetApp,
                "query" to targetQuery
            ),
            requiresScreenContext = intent.category.name.contains("SCREEN")
        )

        context.currentGoal = goal
        if (targetApp != null) context.currentApplication = targetApp
        if (targetQuery != null) {
            context.lastSearch = targetQuery
            context.entities["query"] = targetQuery
        }

        return goal
    }

    private fun isCancellation(text: String): Boolean {
        val clean = text.trim().removeSuffix(".").removeSuffix("!").removeSuffix("?").trim()
        return clean in listOf("stop", "cancel", "never mind", "nevermind", "abort", "don't do that", "stop what you're doing") ||
            clean.startsWith("stop ") || clean.startsWith("cancel ")
    }

    private fun isModification(text: String): Boolean {
        val clean = text.trim().removeSuffix(".").removeSuffix("!").removeSuffix("?").trim()
        return clean.startsWith("actually") ||
            clean.endsWith(" instead") ||
            clean.contains(" instead") ||
            clean.startsWith("no, ") ||
            clean.startsWith("wait, ") ||
            clean.contains("change that to")
    }

    private fun extractModifiedQuery(text: String): String? {
        val clean = text.trim()
            .removeSuffix(".")
            .removeSuffix("!")
            .replace(Regex("^(actually,?|no,?|wait,?)\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+instead[\\.!\\?]*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(search for|search|find|play)\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
            .removeSuffix(".")
            .trim()
        return clean.ifBlank { null }
    }
}
