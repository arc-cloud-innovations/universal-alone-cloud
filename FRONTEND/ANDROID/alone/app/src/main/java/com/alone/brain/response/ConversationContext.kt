package com.alone.brain.response

import com.alone.actions.ActionResult
import com.alone.agent.screen.ApplicationSessionMemory
import com.alone.agent.screen.LiveScreenState
import com.alone.brain.StructuredIntent

/**
 * Record of a dialogue turn in short-term memory.
 */
data class DialogueTurn(
    val speaker: String,
    val text: String,
    val intent: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Short-term conversational context engine for ALONE.
 * Tracks live task state, active entities, queries, and recent dialogue turns
 * to resolve contextual follow-ups such as "Open the first one", "Turn it off",
 * or "What's happening on this screen?".
 */
class ConversationContext {

    companion object {
        val instance by lazy { ConversationContext() }
    }

    var currentApp: String = "System"
    var currentScreen: String = "Home"
    var previousScreen: String = ""
    var currentTask: String? = null
    var previousAction: String? = null
    var lastActionResult: ActionResult? = null
    var lastStructuredIntent: StructuredIntent? = null
    var activeQuery: String? = null
    val activeEntities = mutableListOf<String>()
    val pendingSteps = mutableListOf<String>()
    val recentResults = mutableListOf<com.alone.assistant.results.AssistantResult>()
    val lastResultItems = mutableListOf<com.alone.assistant.results.ResultItem>()
    var pendingActionConfirmation: com.alone.assistant.results.AssistantResult? = null
    private val dialogueHistory = mutableListOf<DialogueTurn>()

    /**
     * Records a structured assistant result to context.
     */
    fun recordResult(result: com.alone.assistant.results.AssistantResult) {
        recentResults.add(result)
        if (recentResults.size > 10) {
            recentResults.removeAt(0)
        }
        if (result.items.isNotEmpty()) {
            lastResultItems.clear()
            lastResultItems.addAll(result.items)
        }
        if (result.requiresConfirmation) {
            pendingActionConfirmation = result
        }
    }

    /**
     * Records a user or assistant utterance in dialogue history.
     */
    fun recordTurn(speaker: String, text: String, intent: String? = null) {
        dialogueHistory.add(DialogueTurn(speaker, text, intent))
        if (dialogueHistory.size > 20) {
            dialogueHistory.removeAt(0)
        }
    }

    /**
     * Synchronizes context with live screen state and session memory.
     */
    fun syncWithScreen(screenState: LiveScreenState) {
        val sessionMemory = ApplicationSessionMemory.instance
        currentApp = if (screenState.appName.isNotBlank() && screenState.appName != "System") screenState.appName else sessionMemory.currentApp
        currentScreen = if (screenState.screenTitle.isNotBlank()) screenState.screenTitle else sessionMemory.currentScreen

        // Update active entities with visible media cards or primary texts
        if (screenState.mediaCards.isNotEmpty()) {
            activeEntities.clear()
            screenState.mediaCards.forEach { card ->
                val label = card.semanticLabel
                if (label.isNotBlank()) {
                    activeEntities.add(label)
                }
            }
        }
    }

    /**
     * Resolves a contextual follow-up user query against live screen and session history.
     * Examples:
     * - "Open the first one" -> clicks first video or media result
     * - "Play the first result" -> clicks first media item
     * - "Turn it off" -> toggles last manipulated switch or flashlight
     * - "What is this?" / "What's happening on this screen?" -> reads screen context
     */
    fun resolveFollowUp(rawQuery: String, liveScreen: LiveScreenState): StructuredIntent? {
        val clean = rawQuery.trim().lowercase().replace(Regex("[?.!,'\"\\-_]"), " ").replace(Regex("\\s+"), " ").trim()

        // 0. Pending Action Confirmation ("yes", "confirm", "create it", "add it", "cancel", "no")
        if (pendingActionConfirmation != null) {
            val isConfirm = clean in listOf("yes", "yeah", "yep", "sure", "do it", "confirm", "create it", "create event", "add it", "add to calendar", "go ahead", "proceed", "yes do it")
            val isCancel = clean in listOf("no", "nope", "cancel", "don't", "dont", "stop", "dismiss", "nevermind", "cancel it")
            if (isConfirm) {
                val pending = pendingActionConfirmation!!
                pendingActionConfirmation = null
                val firstItem = pending.items.firstOrNull()
                val meta = firstItem?.metadata ?: emptyMap()
                return StructuredIntent(
                    intent = "CONFIRM_ACTION",
                    target = pending.title,
                    parameters = meta + mapOf("action" to "CONFIRM", "confirmed" to true),
                    raw_text = rawQuery
                )
            } else if (isCancel) {
                pendingActionConfirmation = null
                return StructuredIntent(
                    intent = "CANCEL_ACTION",
                    target = "Cancelled",
                    parameters = mapOf("action" to "CANCEL"),
                    raw_text = rawQuery
                )
            }
        }

        // 0.1 Open latest / top result item from previous query (e.g. "open the latest one", "open latest presentation")
        val isLatestItem = clean in listOf(
            "open the latest one", "open latest one", "open latest", "open the latest",
            "open the newest one", "open the most recent one", "open most recent one",
            "open recent one", "open latest file", "open latest presentation"
        )
        if (isLatestItem && lastResultItems.isNotEmpty()) {
            val topItem = lastResultItems.first()
            return StructuredIntent(
                intent = "OPEN_RESULT_ITEM",
                target = topItem.title,
                parameters = mapOf(
                    "action" to "OPEN_URI",
                    "uri" to (topItem.uri ?: topItem.actionPayload ?: ""),
                    "itemTitle" to topItem.title
                ),
                raw_text = rawQuery
            )
        }

        // 0.2 Call / Message contact from recent results ("call him", "call her", "message him", "message her")
        val isCallFollowUp = clean in listOf("call him", "call her", "call them", "call this number", "dial it")
        if (isCallFollowUp) {
            val contactItem = lastResultItems.firstOrNull { it.iconType == "CONTACT" }
                ?: recentResults.firstOrNull { it.type == com.alone.assistant.results.ResultType.PERSON }?.items?.firstOrNull()
            if (contactItem != null && !contactItem.subtitle.isNullOrBlank()) {
                return StructuredIntent(
                    intent = "CALL_CONTACT",
                    target = contactItem.title,
                    parameters = mapOf("phone" to contactItem.subtitle),
                    raw_text = rawQuery
                )
            }
        }

        // 1. Ordinal item selection ("open the first one", "play the first one", "first result", "second one")
        val isFirstItem = clean in listOf(
            "open the first one", "play the first one", "first one", "open first one",
            "play first one", "first result", "open the first result", "play the first result",
            "open that", "open it", "play it", "watch it"
        )
        if (isFirstItem) {
            // Check if we have a result item (e.g. file, contact, link)
            val firstResultItem = lastResultItems.firstOrNull()
            if (firstResultItem != null && !firstResultItem.uri.isNullOrBlank()) {
                return StructuredIntent(
                    intent = "OPEN_RESULT_ITEM",
                    target = firstResultItem.title,
                    parameters = mapOf(
                        "action" to "OPEN_URI",
                        "uri" to (firstResultItem.uri ?: ""),
                        "itemTitle" to firstResultItem.title
                    ),
                    raw_text = rawQuery
                )
            }

            val targetEntity = activeEntities.firstOrNull() ?: liveScreen.mediaCards.firstOrNull()?.semanticLabel ?: "first video"
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = targetEntity,
                parameters = mapOf("action" to "CLICK", "ordinal" to 0, "target" to targetEntity),
                raw_text = rawQuery
            )
        }

        val isSecondItem = clean in listOf("open the second one", "play the second one", "second one", "second result", "use the second result")
        if (isSecondItem) {
            val targetEntity = activeEntities.getOrNull(1) ?: liveScreen.mediaCards.getOrNull(1)?.semanticLabel ?: "second video"
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = targetEntity,
                parameters = mapOf("action" to "CLICK", "ordinal" to 1, "target" to targetEntity),
                raw_text = rawQuery
            )
        }

        // 2. "What's happening on this screen?" / "What is this?" / "What am I looking at?"
        if (clean in listOf("what is this", "what is this screen", "what's happening on this screen", "whats happening on this screen", "what am i looking at", "tell me what is this")) {
            return StructuredIntent(
                intent = "SCREEN_QUERY",
                target = "context",
                parameters = mapOf("action" to "EXPLAIN_SCREEN"),
                raw_text = rawQuery
            )
        }

        // 3. Pronoun toggle ("turn it off", "turn it on", "switch it off", "switch it on")
        if (clean in listOf("turn it off", "switch it off", "shut it off")) {
            val lastTarget = lastStructuredIntent?.target
            if (lastTarget != null) {
                return StructuredIntent(
                    intent = "DEVICE_CONTROL",
                    target = lastTarget,
                    parameters = mapOf("action" to "TURN_OFF"),
                    raw_text = rawQuery
                )
            }
        }
        if (clean in listOf("turn it on", "switch it on", "enable it")) {
            val lastTarget = lastStructuredIntent?.target
            if (lastTarget != null) {
                return StructuredIntent(
                    intent = "DEVICE_CONTROL",
                    target = lastTarget,
                    parameters = mapOf("action" to "TURN_ON"),
                    raw_text = rawQuery
                )
            }
        }

        // 4. In-app search context: user just said a query directly while on search screen (e.g. "Telugu movies")
        val isSearchScreen = liveScreen.editableElements.any { it.matchesQuery("search") }
        if (isSearchScreen && clean.length in 3..50 && !clean.contains("open ") && !clean.contains("turn ") && !clean.contains("what ")) {
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = rawQuery,
                parameters = mapOf("action" to "SEARCH", "query" to rawQuery),
                raw_text = rawQuery
            )
        }

        return null
    }

    /**
     * Clears conversational state.
     */
    fun clear() {
        currentTask = null
        previousAction = null
        lastActionResult = null
        lastStructuredIntent = null
        activeQuery = null
        activeEntities.clear()
        pendingSteps.clear()
        dialogueHistory.clear()
    }
}
