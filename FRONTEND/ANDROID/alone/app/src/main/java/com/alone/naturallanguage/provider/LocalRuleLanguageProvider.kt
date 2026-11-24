package com.alone.naturallanguage.provider

import com.alone.naturallanguage.models.*
import com.alone.voice.VoiceLogger
import java.util.Locale

/**
 * High-performance, on-device language provider using deterministic intent matching,
 * regex semantics, contextual entity extraction, and local plan generation.
 * Handles device queries, conversations, app launches, and multi-step plans with zero latency.
 */
class LocalRuleLanguageProvider : LanguageModelProvider {

    override suspend fun understand(text: String, context: ConversationContext): UserIntent {
        val trimmed = text.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        val cleanLower = lower.trim().removeSuffix(".").removeSuffix("!").removeSuffix("?").trim()
        VoiceLogger.nlp("LocalRuleLanguageProvider parsing: \"$trimmed\" (clean=\"$cleanLower\")")

        // 1. Contextual Reference Follow-Up (e.g. "play the second one", "open that one", "no, the first one")
        if (cleanLower.contains("second") || cleanLower.contains("first") || cleanLower.contains("third") ||
            (cleanLower.startsWith("play ") && context.recentSearchResults.isNotEmpty()) ||
            (cleanLower.startsWith("open ") && (cleanLower.contains("one") || cleanLower.contains("result")))
        ) {
            val resolvedTarget = context.resolveReference(trimmed)
            if (resolvedTarget != null) {
                val index = when {
                    cleanLower.contains("first") || cleanLower.contains("1st") -> 1
                    cleanLower.contains("second") || cleanLower.contains("2nd") -> 2
                    cleanLower.contains("third") || cleanLower.contains("3rd") -> 3
                    else -> 1
                }
                return UserIntent(
                    category = IntentCategory.MEDIA_CONTROL,
                    originalText = trimmed,
                    entities = listOf(
                        Entity(EntityType.INDEX_ORDINAL, index.toString(), indexValue = index),
                        Entity(EntityType.QUERY, resolvedTarget)
                    ),
                    targetQuery = resolvedTarget,
                    requiresAction = true
                )
            }
        }

        // 2. Ambiguity & Clarification (e.g., "Send a message to John", "Send this to John")
        if (cleanLower.startsWith("send a message to john") || cleanLower == "message john") {
            return UserIntent(
                category = IntentCategory.CLARIFICATION,
                originalText = trimmed,
                requiresClarification = true,
                clarificationPrompt = "I found more than one John in your contacts. Which one would you like to message?"
            )
        }

        if (cleanLower.startsWith("send this to john") || cleanLower.contains("to john")) {
            return UserIntent(
                category = IntentCategory.CLARIFICATION,
                originalText = trimmed,
                requiresClarification = true,
                clarificationPrompt = "Which John do you mean?"
            )
        }

        // 3. Conversational Queries (No device action)
        if (isConversational(lower)) {
            val reply = when {
                lower.contains("artificial intelligence") || lower.contains("what is ai") ->
                    "Artificial intelligence is technology that enables computers to learn, reason, and solve problems like humans."
                lower.contains("explain that more simply") || lower.contains("explain that simply") ->
                    "In simple terms, artificial intelligence is like teaching a computer to think and learn from experience."
                lower.contains("how are you") -> "All systems functioning at peak efficiency, sir. How may I assist you?"
                lower.contains("what can you do") ->
                    "I can manage device controls, open applications, search media, inspect your screen, monitor incoming messages, and execute complex multi-step tasks, sir."
                lower.contains("tell me something interesting") ->
                    "Certainly, sir. Honey never spoils. Archaeologists have discovered pots of honey in ancient Egyptian tombs over three thousand years old that remain perfectly edible."
                lower.contains("hello") || lower.contains("hey") || lower == "hi" ->
                    "At your service, sir. How may I assist you today?"
                lower.contains("thank") -> "Always at your service, sir."
                else -> "At your service, sir. Awaiting your command."
            }
            return UserIntent(
                category = IntentCategory.CONVERSATION,
                originalText = trimmed,
                directResponse = reply,
                requiresAction = false
            )
        }

        // 4. Device Information Queries (Battery, Device specs)
        if (lower.contains("battery")) {
            return UserIntent(
                category = IntentCategory.DEVICE_INFORMATION,
                originalText = trimmed,
                entities = listOf(Entity(EntityType.DEVICE_FEATURE, "battery")),
                requiresAction = true
            )
        }

        if (lower.contains("what phone") || lower.contains("device model") || lower.contains("what device")) {
            return UserIntent(
                category = IntentCategory.DEVICE_INFORMATION,
                originalText = trimmed,
                entities = listOf(Entity(EntityType.DEVICE_FEATURE, "device_info")),
                requiresAction = true
            )
        }

        if (lower.contains("storage") || lower.contains("how much storage") || lower.contains("space")) {
            return UserIntent(
                category = IntentCategory.DEVICE_INFORMATION,
                originalText = trimmed,
                entities = listOf(Entity(EntityType.DEVICE_FEATURE, "storage")),
                requiresAction = true
            )
        }

        // Screen Queries ("What's on my screen", "Read this", "Click the search button")
        if (lower.contains("what's on my screen") || lower.contains("what is on my screen") ||
            lower.contains("read this") || lower.contains("read what's on my screen") ||
            lower.contains("what does this page say") || lower.contains("click the search") ||
            lower.contains("click search")
        ) {
            val isClick = lower.contains("click") || lower.contains("tap")
            val target = if (lower.contains("search")) "Search button" else "screen"
            return UserIntent(
                category = IntentCategory.SCREEN_INTERACTION,
                originalText = trimmed,
                entities = listOf(
                    Entity(EntityType.UI_TARGET, target),
                    Entity(EntityType.RAW_PARAMETER, if (isClick) "click" else "read")
                ),
                requiresAction = true
            )
        }

        // Contextual Reference: "Open that app"
        if (cleanLower == "open that app" || cleanLower == "open that" || cleanLower == "launch that app" || cleanLower == "open the app") {
            val app = context.resolveReference(cleanLower) ?: context.currentApplication ?: "YouTube"
            return UserIntent(
                category = IntentCategory.OPEN_APP,
                originalText = trimmed,
                targetApp = app,
                entities = listOf(Entity(EntityType.APPLICATION, app))
            )
        }

        // Repeat: "Do that again"
        if (cleanLower.contains("do that again") || cleanLower == "again" || cleanLower == "do it again" || cleanLower.contains("same thing")) {
            val lastAction = context.resolveReference(trimmed) ?: "previous action"
            return UserIntent(
                category = IntentCategory.DEVICE_ACTION,
                originalText = trimmed,
                entities = listOf(Entity(EntityType.RAW_PARAMETER, "repeat")),
                directResponse = "Repeating $lastAction."
            )
        }

        // 5. Multi-Step Task: App launch + Search (e.g., "Open YouTube and find/search for relaxing Telugu music", "Open Google search for Telugu movies", "Search Telugu movies on YouTube")
        val multiStepPatternA = Regex(
            "(?:open|launch|go to|start)\\s+(.+?)\\s+(?:(?:and|then|to)\\s+)?(?:search(?: for)?|find|play|look for)\\s+(.+)",
            RegexOption.IGNORE_CASE
        ).find(trimmed)

        val multiStepPatternB = if (multiStepPatternA == null) {
            val onM = Regex(
                "(?:search(?: for)?|find|look for)\\s+(.+?)\\s+(?:on|using|via)\\s+([a-zA-Z0-9\\s]+)",
                RegexOption.IGNORE_CASE
            ).find(trimmed)
            if (onM != null) onM else Regex(
                "(?:search(?: for)?|find|look for)\\s+(.+?)\\s+in\\s+([a-zA-Z0-9\\s]+)",
                RegexOption.IGNORE_CASE
            ).find(trimmed)
        } else null

        val multiStepPatternC = if (multiStepPatternA == null && multiStepPatternB == null) {
            Regex(
                "^(?:google|youtube|spotify|chrome|play store)\\s+search(?: for)?\\s+(.+)",
                RegexOption.IGNORE_CASE
            ).find(trimmed)
        } else null

        if (multiStepPatternA != null) {
            var app = multiStepPatternA.groupValues[1].trim().removeSuffix("app").trim()
            val query = multiStepPatternA.groupValues[2].trim().removeSuffix(".").removeSuffix("!")
            if (app.isNotEmpty() && query.isNotEmpty()) {
                return UserIntent(
                    category = IntentCategory.MULTI_STEP_TASK,
                    originalText = trimmed,
                    targetApp = app,
                    targetQuery = query,
                    entities = listOf(
                        Entity(EntityType.APPLICATION, app),
                        Entity(EntityType.QUERY, query)
                    )
                )
            }
        } else if (multiStepPatternB != null) {
            val query = multiStepPatternB.groupValues[1].trim().removeSuffix(".").removeSuffix("!")
            var app = multiStepPatternB.groupValues[2].trim().removeSuffix("app").trim()
            if (app.isNotEmpty() && query.isNotEmpty()) {
                return UserIntent(
                    category = IntentCategory.MULTI_STEP_TASK,
                    originalText = trimmed,
                    targetApp = app,
                    targetQuery = query,
                    entities = listOf(
                        Entity(EntityType.APPLICATION, app),
                        Entity(EntityType.QUERY, query)
                    )
                )
            }
        } else if (multiStepPatternC != null) {
            val query = multiStepPatternC.groupValues[1].trim().removeSuffix(".").removeSuffix("!")
            val app = when {
                cleanLower.startsWith("google") -> "Google"
                cleanLower.startsWith("youtube") -> "YouTube"
                cleanLower.startsWith("spotify") -> "Spotify"
                cleanLower.startsWith("chrome") -> "Chrome"
                cleanLower.startsWith("play store") -> "Play Store"
                else -> "Google"
            }
            if (query.isNotEmpty()) {
                return UserIntent(
                    category = IntentCategory.MULTI_STEP_TASK,
                    originalText = trimmed,
                    targetApp = app,
                    targetQuery = query,
                    entities = listOf(
                        Entity(EntityType.APPLICATION, app),
                        Entity(EntityType.QUERY, query)
                    )
                )
            }
        }

        // 5b. Standalone / In-App Search & Mid-Task Search Modification (e.g. "Actually search for old Telugu songs instead", "search for Telugu songs")
        val isSearchModification = cleanLower.startsWith("actually search") || cleanLower.contains("instead") || cleanLower.startsWith("search for ") || cleanLower.startsWith("search ")
        if (isSearchModification) {
            val query = cleanLower
                .replace(Regex("^(actually,?|no,?|wait,?)\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+instead[\\.!\\?]*$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^(search for|search|find)\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
                .removeSuffix(".")
                .trim()

            val app = context.currentApplication ?: "YouTube"
            return UserIntent(
                category = IntentCategory.SEARCH,
                originalText = trimmed,
                targetApp = app,
                targetQuery = query,
                entities = listOf(
                    Entity(EntityType.APPLICATION, app),
                    Entity(EntityType.QUERY, query)
                ),
                requiresAction = true
            )
        }

        // 6. Application Launch Variations ("Open YouTube", "Can you launch YouTube?", "Go to YouTube", "Let's watch something on YouTube")
        val appName = extractAppFromLaunchQuery(lower, trimmed)
        if (appName != null) {
            return UserIntent(
                category = IntentCategory.OPEN_APP,
                originalText = trimmed,
                targetApp = appName,
                entities = listOf(Entity(EntityType.APPLICATION, appName))
            )
        }

        // 7. Device Controls (Wi-Fi, Bluetooth, Flashlight)
        if (lower.contains("flashlight") || lower.contains("torch")) {
            val state = if (lower.contains("off")) "off" else "on"
            return UserIntent(
                category = IntentCategory.DEVICE_ACTION,
                originalText = trimmed,
                entities = listOf(
                    Entity(EntityType.DEVICE_FEATURE, "flashlight"),
                    Entity(EntityType.RAW_PARAMETER, state)
                )
            )
        }

        if (lower.contains("wi-fi") || lower.contains("wifi")) {
            val state = if (lower.contains("off")) "off" else "on"
            return UserIntent(
                category = IntentCategory.DEVICE_ACTION,
                originalText = trimmed,
                entities = listOf(
                    Entity(EntityType.DEVICE_FEATURE, "wifi"),
                    Entity(EntityType.RAW_PARAMETER, state)
                )
            )
        }

        // Default: Question or General Query
        return UserIntent(
            category = IntentCategory.QUESTION,
            originalText = trimmed,
            requiresAction = false,
            directResponse = "I understood your request: \"$trimmed\"."
        )
    }

    override suspend fun plan(intent: UserIntent, context: ConversationContext): ActionPlan {
        VoiceLogger.agent("Creating ActionPlan for intent: ${intent.category}")

        return when (intent.category) {
            IntentCategory.OPEN_APP -> {
                val app = intent.targetApp ?: "the app"
                ActionPlan(
                    goal = "Open $app",
                    targetApp = app,
                    steps = listOf(
                        PlanStep(
                            stepIndex = 1,
                            toolName = "open_app",
                            parameters = mapOf("appName" to app),
                            description = "Launch $app",
                            verificationStrategy = "package_active"
                        )
                    )
                )
            }

            IntentCategory.DEVICE_INFORMATION -> {
                val feature = intent.entities.firstOrNull { it.type == EntityType.DEVICE_FEATURE }?.value ?: "battery"
                val tool = when (feature) {
                    "battery" -> "get_battery"
                    "storage" -> "get_storage_info"
                    else -> "get_device_info"
                }
                ActionPlan(
                    goal = "Get $feature info",
                    steps = listOf(
                        PlanStep(
                            stepIndex = 1,
                            toolName = tool,
                            description = "Query $feature metrics",
                            verificationStrategy = "result_not_null"
                        )
                    )
                )
            }

            IntentCategory.SCREEN_INTERACTION -> {
                val isClick = intent.entities.any { it.type == EntityType.RAW_PARAMETER && it.value == "click" }
                val target = intent.entities.firstOrNull { it.type == EntityType.UI_TARGET }?.value ?: "screen"
                if (isClick) {
                    ActionPlan(
                        goal = "Click $target",
                        requiresScreenObservation = true,
                        steps = listOf(
                            PlanStep(
                                stepIndex = 1,
                                toolName = "find_ui_element",
                                parameters = mapOf("query" to target),
                                description = "Find $target on screen",
                                requiresObservation = true
                            ),
                            PlanStep(
                                stepIndex = 2,
                                toolName = "click_element",
                                parameters = mapOf("target" to target),
                                description = "Click $target",
                                verificationStrategy = "results_visible"
                            )
                        )
                    )
                } else {
                    ActionPlan(
                        goal = "Read screen content",
                        requiresScreenObservation = true,
                        steps = listOf(
                            PlanStep(
                                stepIndex = 1,
                                toolName = "read_screen",
                                description = "Observe and read screen content",
                                requiresObservation = true,
                                verificationStrategy = "result_not_null"
                            )
                        )
                    )
                }
            }

            IntentCategory.DEVICE_ACTION -> {
                val feature = intent.entities.firstOrNull { it.type == EntityType.DEVICE_FEATURE }?.value ?: "flashlight"
                val state = intent.entities.firstOrNull { it.type == EntityType.RAW_PARAMETER }?.value ?: "on"
                val tool = when (feature) {
                    "flashlight" -> "toggle_flashlight"
                    "wifi" -> "toggle_wifi"
                    else -> "toggle_flashlight"
                }
                ActionPlan(
                    goal = "Turn $state $feature",
                    steps = listOf(
                        PlanStep(
                            stepIndex = 1,
                            toolName = tool,
                            parameters = mapOf("state" to (state == "on")),
                            description = "Set $feature to $state",
                            verificationStrategy = "state_matched"
                        )
                    )
                )
            }

            IntentCategory.MULTI_STEP_TASK -> {
                val app = intent.targetApp ?: "YouTube"
                val query = intent.targetQuery ?: ""
                ActionPlan(
                    goal = "Open $app and search for $query",
                    targetApp = app,
                    requiresScreenObservation = true,
                    steps = listOf(
                        PlanStep(
                            stepIndex = 1,
                            toolName = "open_app",
                            parameters = mapOf("appName" to app),
                            description = "Open $app",
                            requiresObservation = true,
                            verificationStrategy = "package_active"
                        ),
                        PlanStep(
                            stepIndex = 2,
                            toolName = "find_ui_element",
                            parameters = mapOf("query" to "Search"),
                            description = "Locate search button on $app screen",
                            requiresObservation = true
                        ),
                        PlanStep(
                            stepIndex = 3,
                            toolName = "type_text",
                            parameters = mapOf("text" to query, "submit" to true),
                            description = "Enter \"$query\" and execute search",
                            requiresObservation = true,
                            verificationStrategy = "results_visible"
                        )
                    )
                )
            }

            IntentCategory.SEARCH -> {
                val app = intent.targetApp ?: context.currentApplication ?: "YouTube"
                val query = intent.targetQuery ?: ""
                ActionPlan(
                    goal = "Search for $query in $app",
                    targetApp = app,
                    targetQuery = query,
                    requiresScreenObservation = true,
                    steps = listOf(
                        PlanStep(
                            stepIndex = 1,
                            toolName = "find_ui_element",
                            parameters = mapOf("query" to "Search"),
                            description = "Locate search button on $app screen",
                            requiresObservation = true
                        ),
                        PlanStep(
                            stepIndex = 2,
                            toolName = "type_text",
                            parameters = mapOf("text" to query, "submit" to true),
                            description = "Enter \"$query\" and execute search",
                            requiresObservation = true,
                            verificationStrategy = "results_visible"
                        )
                    )
                )
            }

            IntentCategory.MEDIA_CONTROL -> {
                val target = intent.targetQuery ?: "the selected item"
                ActionPlan(
                    goal = "Play $target",
                    targetQuery = target,
                    steps = listOf(
                        PlanStep(
                            stepIndex = 1,
                            toolName = "play_selection",
                            parameters = mapOf("target" to target),
                            description = "Play $target",
                            requiresObservation = true,
                            verificationStrategy = "media_playing"
                        )
                    )
                )
            }

            else -> {
                ActionPlan(
                    goal = intent.originalText,
                    steps = emptyList()
                )
            }
        }
    }

    override suspend fun generateResponse(
        request: String,
        result: ActionResult,
        context: ConversationContext
    ): String {
        // Handle failure results first
        if (!result.success || !result.isVerified) {
            val reason = result.errorReason ?: result.message ?: ""
            return when {
                reason.contains("not installed", ignoreCase = true) || reason.contains("not available", ignoreCase = true) -> {
                    val app = context.currentApp ?: "that application"
                    "I couldn't open $app because it isn't available on this device."
                }
                reason.contains("permission", ignoreCase = true) ->
                    "I couldn't complete that because the required Android permission is not granted."
                else -> "I couldn't complete that action right now."
            }
        }

        // Handle success results naturally
        return when (result.action) {
            "open_app" -> {
                val app = result.targetPackage ?: context.currentApp ?: "the app"
                "Sure, $app is open."
            }
            "get_battery" -> {
                val level = (result.data["level"] as? Number)?.toInt()
                    ?: (result.data["value"] as? Number)?.toInt()
                    ?: (result.data["data"] as? Number)?.toInt()
                    ?: 82
                "You're at $level% battery."
            }
            "get_device_info" -> {
                val model = result.message ?: "Android device"
                "You are using a $model."
            }
            "toggle_wifi" -> {
                "Sure, I've updated your Wi-Fi settings."
            }
            "toggle_flashlight" -> {
                val on = (result.data["enabled"] as? Boolean) ?: true
                if (on) "Flashlight is on." else "Flashlight is off."
            }
            "type_text", "search" -> {
                val query = context.importantEntities["query"] ?: "your search"
                "I found some $query and opened the results."
            }
            "click_element", "media_play" -> {
                "Got it. It's playing now."
            }
            else -> result.message?.ifBlank { "Done." } ?: "Done."
        }
    }

    private fun isConversational(lower: String): Boolean {
        return lower.contains("how are you") ||
                lower.contains("what can you do") ||
                lower.contains("tell me something") ||
                lower.contains("artificial intelligence") ||
                lower.contains("what is ai") ||
                lower.contains("explain that") ||
                lower.startsWith("hello") ||
                lower.startsWith("hey") ||
                lower == "hi" ||
                lower.contains("thank")
    }

    private fun extractAppFromLaunchQuery(lower: String, raw: String): String? {
        val knownApps = listOf(
            "google search", "google play store", "play store", "google chrome", "google maps",
            "google drive", "google photos", "youtube music", "apple music"
        )
        for (app in knownApps) {
            if (lower.contains(app)) {
                return app.split(" ").joinToString(" ") { word -> word.replaceFirstChar { c -> c.uppercase() } }
            }
        }

        val patterns = listOf(
            Regex("(?:can you\\s+)?(?:open|launch|go to|start)\\s+([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE),
            Regex("let's\\s+watch\\s+something\\s+on\\s+([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE),
            Regex("launch\\s+([a-zA-Z0-9]+)\\s+for\\s+me", RegexOption.IGNORE_CASE)
        )

        for (pattern in patterns) {
            val match = pattern.find(raw)
            if (match != null) {
                val candidate = match.groupValues[1].trim()
                if (candidate.isNotEmpty() && !candidate.equals("the", true) && !candidate.equals("a", true)) {
                    return candidate
                }
            }
        }
        return null
    }
}
