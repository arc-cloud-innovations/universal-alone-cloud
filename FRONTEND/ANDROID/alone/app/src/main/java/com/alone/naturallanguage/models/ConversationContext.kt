package com.alone.naturallanguage.models

import java.util.UUID

/**
 * Record of a single dialogue turn in conversational history.
 */
data class DialogueTurn(
    val speaker: String, // "USER" or "ASSISTANT"
    val text: String,
    val intent: UserIntent? = null,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Contextual state tracking for multi-turn conversations and reference resolution.
 * Tracks conversationId, previousMessages, currentApplication, previousApplication,
 * currentScreen, currentTask, currentGoal, selectedItem, lastSearch, lastAction,
 * lastToolResult, lastSuccessfulAction, pendingQuestion, userPreferences, entities, references.
 */
class ConversationContext(
    val conversationId: String = UUID.randomUUID().toString()
) {

    var currentApplication: String? = null
        get() = field ?: currentApp
        set(value) {
            if (field != null && field != value) {
                previousApplication = field
            }
            field = value
            currentApp = value
        }

    var previousApplication: String? = null
    var currentApp: String? = null
    var currentScreen: String? = null
    var currentScreenPackage: String? = null
    var currentScreenTitle: String? = null
    var currentTask: String? = null
    var currentGoal: UserGoal? = null
    var selectedItem: String? = null
    var lastSearch: String? = null
    var lastAction: String? = null
    var lastToolResult: ActionResult? = null
    var lastSuccessfulAction: String? = null
    var pendingQuestion: String? = null

    val userPreferences = mutableMapOf<String, String>()
    val entities = mutableMapOf<String, String>()
    val references = mutableMapOf<String, String>()

    var previousUserMessage: String? = null
    var previousAssistantResponse: String? = null

    val previousActions = mutableListOf<String>()
    val importantEntities: MutableMap<String, String>
        get() = entities

    val recentSearchResults = mutableListOf<String>()
    private val dialogueHistory = mutableListOf<DialogueTurn>()

    val previousMessages: List<DialogueTurn>
        get() = dialogueHistory.toList()

    fun recordTurn(speaker: String, text: String, intent: UserIntent? = null) {
        if (speaker == "USER") {
            previousUserMessage = text
        } else {
            previousAssistantResponse = text
        }
        dialogueHistory.add(DialogueTurn(speaker, text, intent))
        if (dialogueHistory.size > 25) {
            dialogueHistory.removeAt(0)
        }
    }

    fun getHistory(): List<DialogueTurn> = dialogueHistory.toList()

    fun recordActionExecution(action: String, result: ActionResult) {
        lastAction = action
        lastToolResult = result
        previousActions.add(action)
        if (result.success) {
            lastSuccessfulAction = action
        }
        if (previousActions.size > 15) {
            previousActions.removeAt(0)
        }
    }

    fun clear() {
        currentApplication = null
        previousApplication = null
        currentApp = null
        currentScreen = null
        currentScreenPackage = null
        currentScreenTitle = null
        currentTask = null
        currentGoal = null
        selectedItem = null
        lastSearch = null
        lastAction = null
        lastToolResult = null
        lastSuccessfulAction = null
        pendingQuestion = null
        previousUserMessage = null
        previousAssistantResponse = null
        userPreferences.clear()
        entities.clear()
        references.clear()
        previousActions.clear()
        recentSearchResults.clear()
        dialogueHistory.clear()
    }

    /**
     * Resolves pronouns or ordinals such as "the second one", "play it", "first result",
     * "that app", "do it again", "the video you found" against previous context.
     */
    fun resolveReference(input: String): String? {
        val lower = input.lowercase().trim()

        // 1. Ordinals & index references ("second one", "the first one", "3rd result", "last")
        val ordinalIndex = when {
            lower.contains("first") || lower.contains("1st") -> 1
            lower.contains("second") || lower.contains("2nd") -> 2
            lower.contains("third") || lower.contains("3rd") -> 3
            lower.contains("fourth") || lower.contains("4th") -> 4
            lower.contains("fifth") || lower.contains("5th") -> 5
            lower.contains("last") -> recentSearchResults.size
            else -> null
        }

        if (ordinalIndex != null) {
            if (ordinalIndex in 1..recentSearchResults.size) {
                val resolved = recentSearchResults[ordinalIndex - 1]
                selectedItem = resolved
                references["selectedItem"] = resolved
                return resolved
            } else if (recentSearchResults.isNotEmpty()) {
                val resolved = recentSearchResults.first()
                selectedItem = resolved
                return resolved
            }
        }

        // 2. "that app" or "the app"
        if (lower.contains("that app") || lower.contains("the app")) {
            return currentApplication ?: previousApplication ?: entities["application"]
        }

        // 3. "the video you found" or "the video"
        if (lower.contains("video you found") || lower.contains("the video") || lower.contains("the song")) {
            return selectedItem ?: lastSearch ?: entities["query"] ?: recentSearchResults.firstOrNull()
        }

        // 4. "again" or "do that again" or "same thing"
        if (lower.contains("again") || lower.contains("same thing")) {
            return lastSuccessfulAction ?: lastAction ?: previousUserMessage
        }

        // 5. "it", "that", "this", "there"
        if (lower.contains("it") || lower.contains("that") || lower.contains("this")) {
            return selectedItem
                ?: lastSearch
                ?: entities["query"]
                ?: currentApplication
                ?: entities["application"]
        }

        return null
    }
}
