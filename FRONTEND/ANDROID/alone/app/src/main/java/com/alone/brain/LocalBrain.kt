package com.alone.brain

import android.util.Log
import com.alone.actions.ActionVocabulary
import com.alone.naturallanguage.models.ActionPlan
import com.alone.naturallanguage.models.PlanStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * On-device, zero-network rule-based AI Brain.
 * Executes fast deterministic parsing, planning, and offline response synthesis.
 */
class LocalBrain(
    private val mistralClient: MistralClient = MistralClient()
) : BrainGateway, StreamingBrain {

    companion object {
        private const val TAG = "LocalBrain"
    }

    override suspend fun healthCheck(): BrainHealth {
        return BrainHealth(
            healthy = true,
            activeProvider = "local_rules",
            message = "On-device rule-based brain operational",
            latencyMs = 1L
        )
    }

    override suspend fun understand(
        request: UserRequest,
        context: AssistantContext
    ): AgentPlan {
        val query = request.query.trim()
        val lower = query.lowercase()

        val steps = mutableListOf<String>()
        var targetIntent = "UNKNOWN"
        var targetParameter = ""

        val isQuestion = QuestionDecomposer.isInformationalQuestion(query) ||
                lower.startsWith("know about") || lower.contains("know about") ||
                lower.startsWith("can u know") || lower.contains("can you know") ||
                lower.startsWith("tell me about") || lower.contains("tell me about") ||
                lower.startsWith("what is") || lower.startsWith("what are") ||
                lower.startsWith("who is") || lower.startsWith("who was") ||
                lower.startsWith("how does") || lower.startsWith("why is") ||
                lower.contains("revenue") || lower.contains("platform") ||
                lower.contains("explain") || lower.contains("history of")

        val searchAppMatchA = if (!isQuestion) {
            Regex(
                "^(?:open|launch|go to|start|switch to)\\s+(.+?)(?:\\s+(?:(?:and|then|to)\\s+)?(?:search(?: for)?|find|play|look for)(?:\\s+(.*))?)?$",
                RegexOption.IGNORE_CASE
            ).find(query)
        } else null

        val searchAppMatchB = if (!isQuestion && searchAppMatchA == null) {
            val onMatch = Regex(
                "(?:search(?: for)?|find|look for)\\s+(.+?)\\s+(?:on|using|via)\\s+([a-zA-Z0-9\\s]+)",
                RegexOption.IGNORE_CASE
            ).find(query)
            if (onMatch != null) {
                onMatch
            } else {
                Regex(
                    "(?:search(?: for)?|find|look for)\\s+(.+?)\\s+in\\s+([a-zA-Z0-9\\s]+)",
                    RegexOption.IGNORE_CASE
                ).find(query)
            }
        } else null

        val searchAppMatchC = if (!isQuestion && searchAppMatchA == null && searchAppMatchB == null) {
            Regex(
                "^(?:google|youtube|spotify|chrome|play store)\\s+search(?: for)?\\s+(.+)",
                RegexOption.IGNORE_CASE
            ).find(query)
        } else null

        when {
            searchAppMatchA != null -> {
                val app = searchAppMatchA.groupValues[1].trim().removeSuffix(".").removeSuffix("!").removeSuffix("app").trim()
                val queryParam = searchAppMatchA.groupValues.getOrNull(2)?.trim()?.removeSuffix(".")?.removeSuffix("!") ?: ""
                if (queryParam.isNotBlank()) {
                    targetIntent = "OPEN_AND_SEARCH"
                    targetParameter = "$app: $queryParam"
                    steps.add("Launch $app in foreground")
                    steps.add("Search for \"$queryParam\" in $app")
                    steps.add("Verify search results displayed")
                } else {
                    targetIntent = "OPEN_APP"
                    targetParameter = app
                    steps.add("Locate application $app")
                    steps.add("Launch $app in foreground")
                    steps.add("Verify application launch")
                }
            }
            searchAppMatchB != null -> {
                val queryParam = searchAppMatchB.groupValues[1].trim().removeSuffix(".").removeSuffix("!")
                val app = searchAppMatchB.groupValues[2].trim().removeSuffix(".").removeSuffix("!").removeSuffix("app").trim()
                targetIntent = "OPEN_AND_SEARCH"
                targetParameter = "$app: $queryParam"
                steps.add("Launch $app in foreground")
                steps.add("Search for \"$queryParam\" in $app")
                steps.add("Verify search results displayed")
            }
            searchAppMatchC != null -> {
                val queryParam = searchAppMatchC.groupValues[1].trim().removeSuffix(".").removeSuffix("!")
                val app = when {
                    lower.startsWith("google") -> "Google"
                    lower.startsWith("youtube") -> "YouTube"
                    lower.startsWith("spotify") -> "Spotify"
                    lower.startsWith("chrome") -> "Chrome"
                    lower.startsWith("play store") -> "Play Store"
                    else -> "Google"
                }
                targetIntent = "OPEN_AND_SEARCH"
                targetParameter = "$app: $queryParam"
                steps.add("Launch $app in foreground")
                steps.add("Search for \"$queryParam\" in $app")
                steps.add("Verify search results displayed")
            }
            !isQuestion && (lower.startsWith("open ") || lower.startsWith("launch ")) -> {
                targetIntent = "OPEN_APP"
                targetParameter = query.substringAfter(" ").trim().removeSuffix(".").removeSuffix("!")
                steps.add("Locate application $targetParameter")
                steps.add("Launch $targetParameter in foreground")
                steps.add("Verify application launch")
            }
            lower.contains("research") -> {
                targetIntent = "RESEARCH"
                targetParameter = query
                steps.add("Synthesize deep domain knowledge and research")
            }
            !isQuestion && (lower.startsWith("search ") || lower.contains("search for")) -> {
                targetIntent = "SEARCH_WEB"
                targetParameter = if (lower.contains("search for ")) {
                    query.substringAfter("search for ").trim()
                } else {
                    query.substringAfter("search ").trim()
                }
                steps.add("Open browser or default search client")
                steps.add("Execute query for $targetParameter")
                steps.add("Verify results displayed")
            }
            !isQuestion && (lower.contains("turn on ") || lower.contains("turn off ") ||
            lower.contains("wifi") || lower.contains("bluetooth") || lower.contains("flashlight")) -> {
                targetIntent = "DEVICE_CONTROL"
                targetParameter = query
                steps.add("Check device permission requirements")
                steps.add("Apply hardware state toggle")
                steps.add("Confirm state change")
            }
            !isQuestion && (lower.contains("play") || lower.contains("pause") || lower.contains("next song") || lower.contains("stop music")) -> {
                targetIntent = "MEDIA_CONTROL"
                targetParameter = query
                steps.add("Route media key command to active audio session")
                steps.add("Verify playback state")
            }
            !isQuestion && Regex("\\b(?:battery(?:\\s+level|\\s+percentage|\\s+status)?|what\\s+time\\s+is\\s+it|current\\s+time|today'?s\\s+date|what\\s+is\\s+the\\s+date|device\\s+ram|system\\s+memory|device\\s+storage)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> {
                targetIntent = "SYSTEM_INFO"
                targetParameter = query
                steps.add("Query Android system hardware/state metrics")
                steps.add("Synthesize metrics report")
            }
            else -> {
                targetIntent = "CONVERSATION"
                targetParameter = query
                steps.add("Process general knowledge or conversational request")
            }
        }

        return AgentPlan(
            isAllowed = true,
            reason = "Local intent validated",
            steps = steps,
            targetIntent = targetIntent,
            targetParameter = targetParameter,
            requiresScreenObservation = context.hasScreenshot || context.screenText.isNotBlank(),
            requiresConfirmation = targetIntent in listOf("DELETE_DATA", "FACTORY_RESET", "PURCHASE")
        )
    }

    override suspend fun executeConversation(
        request: UserRequest,
        context: AssistantContext
    ): AgentResponse {
        val plan = understand(request, context)
        val responseText = when (plan.targetIntent) {
            "OPEN_AND_SEARCH" -> {
                val parts = plan.targetParameter.split(":", limit = 2)
                val app = parts.getOrNull(0)?.trim() ?: "the application"
                val q = parts.getOrNull(1)?.trim() ?: ""
                if (q.isNotBlank()) {
                    "Opening $app and searching for \"$q\"."
                } else {
                    "Opening $app."
                }
            }
            "OPEN_APP" -> "Opening ${plan.targetParameter}, Sir."
            "SEARCH_WEB" -> "Searching the web for ${plan.targetParameter}."
            "DEVICE_CONTROL" -> "Adjusting device settings as requested."
            "MEDIA_CONTROL" -> "Controlling media playback."
            "SYSTEM_INFO" -> {
                val timeStr = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                val dateStr = java.text.SimpleDateFormat("EEEE, MMMM d, yyyy", java.util.Locale.getDefault()).format(java.util.Date())
                val freeMemMb = (Runtime.getRuntime().freeMemory() / (1024 * 1024))
                "Current device time is $timeStr ($dateStr) with approximately $freeMemMb MB available."
            }
            else -> {
                val solution = mistralClient.answerQuestion(request.query)
                buildString {
                    append(solution.summary)
                    if (solution.items.isNotEmpty()) {
                        append("\n\n")
                        solution.items.forEach { item ->
                            append("• **${item.title}** ${item.subtitle}\n")
                        }
                    }
                }.trim()
            }
        }
        return AgentResponse(
            text = responseText,
            requiresConfirmation = plan.requiresConfirmation,
            isError = false,
            toolResult = null
        )
    }

    override fun streamResponse(
        request: UserRequest,
        context: AssistantContext
    ): Flow<String> = flow {
        val plan = understand(request, context)
        val fullText = when (plan.targetIntent) {
            "OPEN_AND_SEARCH" -> {
                val parts = plan.targetParameter.split(":", limit = 2)
                val app = parts.getOrNull(0)?.trim() ?: "the application"
                val q = parts.getOrNull(1)?.trim() ?: ""
                if (q.isNotBlank()) {
                    "Opening $app and searching for \"$q\"."
                } else {
                    "Opening $app."
                }
            }
            "OPEN_APP" -> "Opening ${plan.targetParameter}."
            "SEARCH_WEB" -> "Searching the web for ${plan.targetParameter}."
            "DEVICE_CONTROL" -> "Adjusting device settings as requested."
            "MEDIA_CONTROL" -> "Controlling media playback."
            "SYSTEM_INFO" -> {
                val timeStr = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                val dateStr = java.text.SimpleDateFormat("EEEE, MMMM d, yyyy", java.util.Locale.getDefault()).format(java.util.Date())
                val freeMemMb = (Runtime.getRuntime().freeMemory() / (1024 * 1024))
                "Current device time is $timeStr ($dateStr) with approximately $freeMemMb MB available."
            }
            else -> {
                val solution = mistralClient.answerQuestion(request.query)
                buildString {
                    append(solution.summary)
                    if (solution.items.isNotEmpty()) {
                        append("\n\n")
                        solution.items.forEach { item ->
                            append("• **${item.title}** ${item.subtitle}\n")
                        }
                    }
                }.trim()
            }
        }

        val words = fullText.split(" ")
        for (i in words.indices) {
            val token = if (i == words.lastIndex) words[i] else words[i] + " "
            emit(token)
            delay(20)
        }
    }

    override fun stream(
        prompt: String,
        model: String,
        context: AssistantContext
    ): Flow<String> = streamResponse(UserRequest(prompt), context)

    /**
     * Produces the normalized ALONE Brain ActionPlan from user query,
     * ensuring LocalBrain and Remote ALONE Brain share the identical action representation.
     */
    suspend fun createActionPlan(
        request: UserRequest,
        context: AssistantContext = AssistantContext(request.query)
    ): ActionPlan {
        val plan = understand(request, context)
        return toActionPlan(plan, request.query)
    }

    fun toActionPlan(agentPlan: AgentPlan, originalQuery: String = ""): ActionPlan {
        if (agentPlan.targetIntent == "OPEN_AND_SEARCH") {
            val parts = agentPlan.targetParameter.split(":", limit = 2)
            val app = parts.getOrNull(0)?.trim() ?: "YouTube"
            val query = parts.getOrNull(1)?.trim() ?: ""

            return ActionPlan(
                goal = "Search $app for $query",
                targetApp = app,
                targetQuery = query,
                requiresScreenObservation = true,
                steps = listOf(
                    PlanStep(
                        stepIndex = 1,
                        toolName = "open_application",
                        parameters = mapOf("application" to app, "appName" to app),
                        description = "Launch $app",
                        verificationStrategy = "package_active",
                        actionType = ActionVocabulary.OPEN_APPLICATION
                    ),
                    PlanStep(
                        stepIndex = 2,
                        toolName = "wait_for_application",
                        parameters = mapOf("application" to app),
                        description = "Wait for $app to be ready",
                        verificationStrategy = "package_active",
                        actionType = ActionVocabulary.WAIT_FOR_APPLICATION
                    ),
                    PlanStep(
                        stepIndex = 3,
                        toolName = "observe_screen",
                        description = "Observe screen state",
                        requiresObservation = true,
                        actionType = ActionVocabulary.OBSERVE_SCREEN
                    ),
                    PlanStep(
                        stepIndex = 4,
                        toolName = "find_ui_element",
                        parameters = mapOf("target" to "search", "query" to "search"),
                        description = "Locate search control",
                        requiresObservation = true,
                        actionType = ActionVocabulary.FIND_UI_ELEMENT
                    ),
                    PlanStep(
                        stepIndex = 5,
                        toolName = "activate_ui_element",
                        parameters = mapOf("target" to "search"),
                        description = "Activate search control",
                        actionType = ActionVocabulary.ACTIVATE_UI_ELEMENT
                    ),
                    PlanStep(
                        stepIndex = 6,
                        toolName = "type_text",
                        parameters = mapOf("text" to query),
                        description = "Type '$query'",
                        actionType = ActionVocabulary.TYPE_TEXT
                    ),
                    PlanStep(
                        stepIndex = 7,
                        toolName = "submit_search",
                        parameters = mapOf("query" to query),
                        description = "Submit search query",
                        actionType = ActionVocabulary.SUBMIT_SEARCH
                    ),
                    PlanStep(
                        stepIndex = 8,
                        toolName = "observe_screen",
                        description = "Observe search results",
                        requiresObservation = true,
                        actionType = ActionVocabulary.OBSERVE_SCREEN
                    ),
                    PlanStep(
                        stepIndex = 9,
                        toolName = "verify_search",
                        parameters = mapOf("query" to query),
                        description = "Verify search results for '$query'",
                        verificationStrategy = "verify_search",
                        actionType = ActionVocabulary.VERIFY
                    )
                )
            )
        }

        if (agentPlan.targetIntent == "OPEN_APP") {
            val app = agentPlan.targetParameter
            return ActionPlan(
                goal = "Open $app",
                targetApp = app,
                steps = listOf(
                    PlanStep(
                        stepIndex = 1,
                        toolName = "open_application",
                        parameters = mapOf("application" to app, "appName" to app),
                        description = "Launch $app",
                        verificationStrategy = "package_active",
                        actionType = ActionVocabulary.OPEN_APPLICATION
                    ),
                    PlanStep(
                        stepIndex = 2,
                        toolName = "wait_for_application",
                        parameters = mapOf("application" to app),
                        description = "Wait for $app to be ready",
                        verificationStrategy = "package_active",
                        actionType = ActionVocabulary.WAIT_FOR_APPLICATION
                    ),
                    PlanStep(
                        stepIndex = 3,
                        toolName = "observe_screen",
                        description = "Observe $app launch",
                        requiresObservation = true,
                        actionType = ActionVocabulary.OBSERVE_SCREEN
                    ),
                    PlanStep(
                        stepIndex = 4,
                        toolName = "verify",
                        parameters = mapOf("expected" to "$app foreground"),
                        description = "Verify $app is open",
                        verificationStrategy = "package_active",
                        actionType = ActionVocabulary.VERIFY
                    )
                )
            )
        }

        return ActionPlan(
            goal = originalQuery.ifBlank { agentPlan.targetIntent },
            steps = agentPlan.steps.mapIndexed { index, desc ->
                PlanStep(
                    stepIndex = index + 1,
                    toolName = agentPlan.targetIntent.lowercase(),
                    description = desc
                )
            }
        )
    }
}
