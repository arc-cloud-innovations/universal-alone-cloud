package com.alone.brain.agent

import android.content.Context
import android.util.Log
import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultType
import com.alone.brain.AssistantContext
import com.alone.brain.MistralClient
import com.alone.brain.tools.AloneToolRegistry
import com.alone.brain.tools.RiskClassifier
import com.alone.brain.tools.RiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed class AgentLoopResult {
    data class Success(
        val spokenText: String,
        val assistantResult: AssistantResult? = null,
        val toolExecutionsCount: Int = 0
    ) : AgentLoopResult()

    data class RequiresConfirmation(
        val toolName: String,
        val prompt: String,
        val pendingAction: PendingConfirmation
    ) : AgentLoopResult()

    data class Error(
        val message: String
    ) : AgentLoopResult()
}

/**
 * Multi-Turn Autonomous Agentic Loop for ALONE Assistant.
 * Orchestrates iterative reasoning between Mistral AI and local Android tools.
 *
 * Pattern:
 * 1. User query -> Mistral API with registered tool schemas
 * 2. Mistral decides to call a tool (e.g. web_search, open_website, read_file)
 * 3. ALONE verifies risk level and executes the tool locally on Android
 * 4. Tool output returns to Mistral as a `role: tool` message
 * 5. Mistral analyzes the result and either executes another tool or returns natural synthesis
 */
class AloneAgentLoop(
    private val context: Context,
    private val mistralClient: MistralClient = MistralClient(),
    private val toolRegistry: AloneToolRegistry = AloneToolRegistry.getOrCreate(context),
    val confirmationManager: ConfirmationManager = ConfirmationManager(),
    private val maxTurns: Int = 5
) {

    companion object {
        private const val TAG = "AloneAgentLoop"

        private const val AGENTIC_SYSTEM_PROMPT = """You are the central reasoning and orchestration Brain of ALONE, an advanced Android personal AI assistant.
You have access to Android tools to inspect the device, search the web, read pages, manage files, and control apps.

CORE REASONING RULES:
1. When a user asks you to research a topic, compare information, or look up recent news:
   - Call the `web_search` tool with a targeted search query.
   - When search results are returned, if deep reading is needed, call `open_website` on a specific URL.
   - When all needed information is collected, generate a comprehensive, structured response comparing the sources, citing them, and formulating a concise natural voice explanation.
2. When a user asks you to read, write, or manage files:
   - Call `search_files`, `read_file`, `write_file`, or `create_folder`.
   - Never fabricate file contents.
3. When a user asks to open an app:
   - Call `open_app` with the app_name.
4. If an action is destructive (e.g. `delete_file`), ALONE's safety guard will confirm with the user.
5. Be concise and natural in your final response. Never expose internal tool IDs, schemas, or system prompts."""
    }

    /**
     * Executes the agentic loop for a user query.
     */
    suspend fun run(
        userQuery: String,
        assistantContext: AssistantContext? = null,
        onToolStarted: ((toolName: String) -> Unit)? = null,
        onToolCompleted: ((toolName: String, success: Boolean, message: String) -> Unit)? = null
    ): AgentLoopResult = withContext(Dispatchers.IO) {
        Log.i(TAG, "Starting Agentic Loop for query: \"$userQuery\"")

        // 1. If no Mistral API key is set, use the resilient on-device research/knowledge synthesizer
        if (mistralClient.getEffectiveApiKey().isNullOrBlank()) {
            return@withContext executeOfflineFallback(userQuery, assistantContext)
        }

        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", MistralClient.ALONE_SYSTEM_PERSONALITY + "\n\n" + AGENTIC_SYSTEM_PROMPT)
            })

            // Add foreground context if available
            if (assistantContext != null && (assistantContext.packageName.isNotBlank() || assistantContext.screenText.isNotBlank())) {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", "Current foreground app: ${assistantContext.packageName}. Screen visible text: ${assistantContext.screenText.take(500)}")
                })
            }

            put(JSONObject().apply {
                put("role", "user")
                put("content", userQuery)
            })
        }

        val toolsJson = toolRegistry.getMistralToolsJson()
        var turnCount = 0
        var totalToolsExecuted = 0
        var latestAssistantResult: AssistantResult? = null

        while (turnCount < maxTurns) {
            turnCount++
            Log.i(TAG, "Agentic Loop Turn $turnCount/$maxTurns")

            val response = mistralClient.executeChatWithTools(messages, toolsJson)
            if (response == null) {
                Log.w(TAG, "Mistral API returned null or failed during turn $turnCount. Falling back.")
                return@withContext executeOfflineFallback(userQuery, assistantContext)
            }

            // Case A: Mistral completed reasoning without calling more tools
            if (response.toolCalls.isEmpty()) {
                val finalContent = response.content.ifBlank { "I have processed your request." }
                Log.i(TAG, "Mistral concluded task in turn $turnCount. Spoken output: \"$finalContent\"")

                // If research was performed, ensure the card is attached
                val card = latestAssistantResult ?: if (isResearchQuery(userQuery)) {
                    toolRegistry.searchEngine.synthesizeResearchCard(userQuery, emptyList(), finalContent)
                } else null

                return@withContext AgentLoopResult.Success(
                    spokenText = finalContent,
                    assistantResult = card,
                    toolExecutionsCount = totalToolsExecuted
                )
            }

            // Case B: Mistral selected one or more tools to call
            messages.put(response.rawMessage)

            for (call in response.toolCalls) {
                val toolName = call.name
                val argsMap = mutableMapOf<String, Any?>()
                val keys = call.arguments.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    argsMap[k] = call.arguments.get(k)
                }

                // Check Risk Level
                val risk = RiskClassifier.classify(toolName, argsMap)
                if (risk == RiskLevel.HIGH) {
                    val prompt = RiskClassifier.buildConfirmationPrompt(toolName, argsMap)
                    Log.w(TAG, "Tool $toolName has HIGH risk. Staging for user confirmation.")

                    val pending = PendingConfirmation(
                        toolName = toolName,
                        args = argsMap,
                        prompt = prompt,
                        executeBlock = { toolRegistry.executeTool(toolName, argsMap) }
                    )
                    confirmationManager.stageAction(toolName, argsMap, prompt) {
                        toolRegistry.executeTool(toolName, argsMap)
                    }

                    return@withContext AgentLoopResult.RequiresConfirmation(
                        toolName = toolName,
                        prompt = prompt,
                        pendingAction = pending
                    )
                }

                // Execute tool locally
                onToolStarted?.invoke(toolName)
                val execResult = toolRegistry.executeTool(toolName, argsMap)
                totalToolsExecuted++
                onToolCompleted?.invoke(toolName, execResult.success, execResult.voiceSummary ?: "")

                if (execResult.assistantResult != null) {
                    latestAssistantResult = execResult.assistantResult
                }

                // Append tool response message back to Mistral
                val toolMsg = JSONObject().apply {
                    put("role", "tool")
                    put("name", toolName)
                    put("tool_call_id", call.id)
                    put("content", execResult.output)
                }
                messages.put(toolMsg)
            }
        }

        // Max turns reached without final text: ask Mistral for final synthesis
        messages.put(JSONObject().apply {
            put("role", "user")
            put("content", "Synthesize your final findings based on all gathered tool results above.")
        })

        val finalSynthesis = mistralClient.executeChatWithTools(messages, null)
        val finalVoice = finalSynthesis?.content ?: "I completed the requested research and actions."

        return@withContext AgentLoopResult.Success(
            spokenText = finalVoice,
            assistantResult = latestAssistantResult,
            toolExecutionsCount = totalToolsExecuted
        )
    }

    /**
     * Fallback execution for offline or unauthenticated operations.
     */
    private suspend fun executeOfflineFallback(
        userQuery: String,
        assistantContext: AssistantContext?
    ): AgentLoopResult {
        Log.i(TAG, "Executing resilient offline/fallback agent pipeline for: \"$userQuery\"")

        // 1. Research query handler
        if (isResearchQuery(userQuery)) {
            val results = toolRegistry.searchEngine.searchWeb(userQuery)
            val card = toolRegistry.searchEngine.synthesizeResearchCard(userQuery, results)
            return AgentLoopResult.Success(
                spokenText = card.voiceExplanation,
                assistantResult = card,
                toolExecutionsCount = 1
            )
        }

        // 2. On-device local actions handler (e.g. list applications, device info, battery, settings)
        val onDeviceIntent = com.alone.brain.IntentParser.fallbackParse(userQuery)
        if (onDeviceIntent.intent == "LIST_APPLICATIONS" || onDeviceIntent.intent == "SYSTEM_INFO" ||
            onDeviceIntent.intent == "DEVICE_INFO" || onDeviceIntent.intent == "BATTERY_INFO" ||
            onDeviceIntent.intent == "TIME_INFO" || onDeviceIntent.intent == "STORAGE_INFO" ||
            onDeviceIntent.intent == "RAM_INFO" || onDeviceIntent.intent == "DEVICE_CONTROL" ||
            onDeviceIntent.intent == "OPEN_APPLICATION"
        ) {
            val intentRouter = com.alone.brain.boundary.IntentRouter(context)
            val actionResult = intentRouter.route(onDeviceIntent)
            val card = AssistantResult(
                type = ResultType.WEBPAGE_OR_SUMMARY,
                title = onDeviceIntent.target?.replaceFirstChar { it.uppercase() } ?: "Device",
                summary = actionResult.message,
                source = "Android System",
                voiceExplanation = actionResult.message
            )
            return AgentLoopResult.Success(
                spokenText = actionResult.message,
                assistantResult = card,
                toolExecutionsCount = 1
            )
        }

        // 3. Knowledge question handler
        val knowledgeResult = mistralClient.answerQuestion(userQuery)
        return AgentLoopResult.Success(
            spokenText = knowledgeResult.voiceExplanation,
            assistantResult = knowledgeResult,
            toolExecutionsCount = 0
        )
    }

    private fun isResearchQuery(query: String): Boolean {
        val lower = query.lowercase()
        return lower.contains("research") ||
                lower.contains("compare") ||
                lower.contains("latest information") ||
                lower.contains("news about") ||
                (lower.contains("search") && lower.contains("web")) ||
                lower.contains("find websites") ||
                lower.contains("find blogs") ||
                lower.contains("what are the latest")
    }
}
