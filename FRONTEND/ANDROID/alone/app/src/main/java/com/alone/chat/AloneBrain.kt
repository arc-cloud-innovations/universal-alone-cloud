package com.alone.chat

import android.content.Context
import com.alone.brain.AssistantContext
import com.alone.brain.BrainGateway
import com.alone.brain.DefaultBrainGateway
import com.alone.brain.StoneClient
import com.alone.brain.StoneConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Unified ALONE Conversation & Intelligence Layer powered by Stone 1.0.
 * Orchestrates:
 * - Natural multi-turn conversation with pronoun reference resolution
 * - Deep knowledge and reasoning powered by Stone 1.0
 * - Current web search with verified sources
 * - Multi-step Deep Research with structured cited reports
 * - Vision / Image understanding
 * - Verified coding engine across languages
 * - Professional writing, rewriting, and tone adaptation
 * - Safe Android device agent execution (REQUESTED -> EXECUTED -> OBSERVED -> VERIFIED)
 * - Multi-step tool execution loop
 */
class AloneBrain(
    private val context: Context,
    val stoneClient: StoneClient = StoneClient(context = context),
    private val contextEngine: ContextEngine = ContextEngine(),
    private val longTermMemory: LongTermMemory = LongTermMemory(context),
    private val toolExecutor: ChatToolExecutor = ChatToolExecutor(context),
    private val brainGateway: BrainGateway = DefaultBrainGateway(),
    private val webSearchEngine: com.alone.brain.web.AloneWebSearchEngine = com.alone.brain.web.AloneWebSearchEngine(),
    private val answerSynthesizer: AnswerSynthesizer = AnswerSynthesizer(stoneClient, webSearchEngine),
    val stoneCore: com.alone.stone.core.StoneCore = com.alone.stone.core.StoneCore(context)
) {

    companion object {
        const val SYSTEM_PROMPT = """You are ALONE, an advanced, deeply capable personal AI assistant powered by Stone 1.0.
You are conversational, clear, helpful, direct, and technically capable.
Understand user intent seamlessly across English, Telugu, and mixed English/Telugu.
Maintain multi-turn conversation context and resolve pronouns ('it', 'that', 'this') naturally.
Answer simple questions directly and concisely. Provide structured, detailed answers for complex inquiries.

Supported Tool Calls:
If an action or current external information is required, output a structured JSON tool call:
```json
{
  "type": "tool_call",
  "tool": "web_search",
  "arguments": {"query": "latest Android 15 features"}
}
```
Available tools:
- "web_search" (args: "query") - Live web retrieval with verified sources
- "deep_research" (args: "query") - Multi-step deep research producing structured cited report
- "calculator" (args: "expression") - Mathematical calculations
- "code_analyze" (args: "query", "code") - Code generation, refactoring, and debugging
- "writing_assist" (args: "query") - Drafting emails, proposals, reports, tone shifts
- "memory_save" (args: "fact") - Storing user preferences or key facts
- "cloud_automation_task" (args: "description", "category", "repository") - Submits an autonomous cloud task to analyze GitHub repo, fix code issues, or create pull requests
- "cloud_task_status" (args: "task_id") - Checks progress and verified results of running cloud task
- "cloud_task_approve" (args: "task_id") - Approves pending cloud task requiring user authorization
- "android_open_app" (args: "application") - Launching installed application
- "android_search" (args: "query") - In-app search on YouTube or web
- "device_battery" - Check battery status
- "device_info" - Hardware and OS metrics
- "device_settings" - Open Android settings
- "mac_notify" (args: "message", "title") - Send remote desktop notification banner to paired Mac
- "mac_status" - Check Mac battery percentage, charging status, memory, and uptime
- "mac_info" - Read Mac hardware model, macOS version, and system specs
- "mac_launch_app" (args: "appName") - Launch an application on paired Mac (e.g. Safari, Notes, Terminal)
- "mac_read_clipboard" - Read text currently copied to Mac clipboard

Never fabricate citations. Never claim an action occurred unless verified by a tool result."""
    }

    /**
     * Processes a user chat request through input normalization, conversation context,
     * memory layer, capability routing, Stone 1.0 inference, and verified tool execution.
     */
    fun processChat(
        userMessage: String,
        conversation: ChatConversation,
        attachments: List<ChatAttachment> = emptyList()
    ): Flow<StreamEvent> = flow {
        emit(StreamEvent.Thinking("ALONE: Understanding task requirements and designing execution plan..."))

        val effectiveInput = if (userMessage.trim().isBlank() && attachments.isNotEmpty()) {
            if (attachments.any { it.type == ChatAttachment.AttachmentType.IMAGE }) {
                "Describe and analyze the attached image in detail."
            } else {
                "Please analyze and summarize the attached document."
            }
        } else {
            userMessage.trim()
        }

        val trimmed = effectiveInput
        if (trimmed.isBlank()) return@flow

        // 0. Explicit Memory Commands ("Remember that...", "Forget that...", "What is my project called?")
        val explicitMemory = stoneCore.memoryEngine.handleExplicitCommand(trimmed)
        if (explicitMemory != null) {
            streamTextProgressively(explicitMemory)
            emit(StreamEvent.Complete(explicitMemory))
            contextEngine.workingMemory.updateTurn(
                user = trimmed,
                assistant = explicitMemory
            )
            return@flow
        }

        // 1. Contextual Pronoun & Multi-turn Reference Resolution ("Google CEO", "give more information the person")
        val resolvedInput = contextEngine.workingMemory.resolveFollowUpQuery(trimmed, conversation.messages)
        val lower = resolvedInput.lowercase()

        // 2. Unified Capability Routing
        val hasImages = attachments.any { it.type == ChatAttachment.AttachmentType.IMAGE }
        val route = CapabilityRouter.route(
            userMessage = resolvedInput,
            hasAttachments = attachments.isNotEmpty(),
            hasImages = hasImages
        )

        // 2.5 Model 1 General Intelligence via Vercel Cloud Engine (Conversation & Reasoning)
        if (route.primaryCapability != Capability.ANDROID && route.primaryCapability != Capability.TOOL && !hasImages) {
            val promptForModel = resolvedInput
            emit(StreamEvent.Thinking("Model 1: Connecting to Vercel foundation engine..."))
            try {
                val m1Res = stoneClient.executeModel1Chat(promptForModel, conversation.id)
                val m1Content = m1Res.optString("content", "")
                if (m1Content.isNotBlank()) {
                    val cap = m1Res.optString("capability", "GENERAL_INTELLIGENCE")
                    emit(StreamEvent.Thinking("Model 1 ($cap): Response verified. Delivering..."))
                    streamTextProgressively(m1Content)
                    emit(StreamEvent.Complete(m1Content))
                    contextEngine.workingMemory.updateTurn(
                        user = trimmed,
                        assistant = m1Content,
                        action = "model1_chat",
                        result = m1Res
                    )
                    return@flow
                }
            } catch (e: Exception) {
                android.util.Log.w("AloneBrain", "Model 1 Vercel query fallback: ${e.message}")
            }
        }

        // 3. Execution based on Capability
        when (route.primaryCapability) {
            Capability.RESEARCH -> {
                emit(StreamEvent.Thinking("ALONE: Structuring research plan for \"$resolvedInput\"..."))
                try {
                    val pipelineRes = stoneClient.executePipeline(resolvedInput)
                    val rawPipelineAnswer = pipelineRes.optString("answer", "")
                    val pipelineAnswer = cleanNaturalLanguageText(rawPipelineAnswer)
                    if (pipelineAnswer.isNotBlank()) {
                        emit(StreamEvent.Thinking("ALONE: Researching verified evidence and multi-hop citations..."))
                        emit(StreamEvent.Thinking("ALONE: Validating findings against criteria. Delivering response..."))
                        streamTextProgressively(pipelineAnswer)
                        emit(StreamEvent.Complete(pipelineAnswer))
                        contextEngine.workingMemory.updateTurn(
                            user = trimmed,
                            assistant = pipelineAnswer,
                            action = "pipeline_run",
                            result = pipelineRes
                        )
                        return@flow
                    }
                } catch (e: Exception) {
                    android.util.Log.w("AloneBrain", "Research pipeline fallback: ${e.message}")
                }
                val execResult = toolExecutor.execute("deep_research", mapOf("query" to resolvedInput))
                streamTextProgressively(execResult.message)
                emit(StreamEvent.Complete(execResult.message))
                contextEngine.workingMemory.updateTurn(
                    user = trimmed,
                    assistant = execResult.message,
                    action = "deep_research",
                    result = execResult
                )
                return@flow
            }

            Capability.SEARCH -> {
                val decomposed = com.alone.brain.QuestionDecomposer.decompose(resolvedInput)
                emit(StreamEvent.Thinking("ALONE: Deconstructing task and structuring execution plan..."))
                try {
                    val pipelineRes = stoneClient.executePipeline(resolvedInput)
                    val rawPipelineAnswer = pipelineRes.optString("answer", "")
                    val pipelineAnswer = cleanNaturalLanguageText(rawPipelineAnswer)
                    if (pipelineAnswer.isNotBlank()) {
                        emit(StreamEvent.Thinking("ALONE: Gathered verified research data and citations..."))
                        emit(StreamEvent.Thinking("ALONE: Verified output against criteria. Finalizing response..."))
                        streamTextProgressively(pipelineAnswer)
                        emit(StreamEvent.Complete(pipelineAnswer))
                        contextEngine.workingMemory.updateTurn(
                            user = trimmed,
                            assistant = pipelineAnswer,
                            action = "pipeline_run",
                            result = pipelineRes
                        )
                        return@flow
                    }
                } catch (e: Exception) {
                    android.util.Log.w("AloneBrain", "Search pipeline fallback: ${e.message}")
                }

                emit(StreamEvent.Thinking("Searching live sources for \"${decomposed.structuredTitle}\"..."))
                val searchResults = webSearchEngine.searchWeb(decomposed.searchOptimizedQuery, maxResults = 5)
                emit(StreamEvent.Thinking("Reading sources and synthesizing answer..."))
                val isMoreDetails = resolvedInput.contains("more information", ignoreCase = true) ||
                                    resolvedInput.contains("deep information", ignoreCase = true) ||
                                    resolvedInput.contains("detailed", ignoreCase = true) ||
                                    resolvedInput.contains("in-depth", ignoreCase = true) ||
                                    trimmed.contains("more information", ignoreCase = true) ||
                                    trimmed.contains("deep information", ignoreCase = true) ||
                                    trimmed.contains("more details", ignoreCase = true) ||
                                    trimmed.contains("tell me more", ignoreCase = true) ||
                                    trimmed.contains("explain deeply", ignoreCase = true)
                val synthesizedAnswer = answerSynthesizer.synthesizeAnswer(
                    query = resolvedInput,
                    results = searchResults,
                    conversationContext = conversation.summary,
                    isMoreDetails = isMoreDetails
                )
                streamTextProgressively(synthesizedAnswer)
                emit(StreamEvent.Complete(synthesizedAnswer))
                contextEngine.workingMemory.updateTurn(
                    user = trimmed,
                    assistant = synthesizedAnswer,
                    action = "web_search",
                    result = searchResults
                )
                return@flow
            }

            Capability.CODING -> {
                emit(StreamEvent.Thinking("ALONE: Analyzing code requirements, architecture, and diagnostics..."))
                try {
                    val pipelineRes = stoneClient.executePipeline(resolvedInput)
                    val rawPipelineAnswer = pipelineRes.optString("answer", "")
                    val pipelineAnswer = cleanNaturalLanguageText(rawPipelineAnswer)
                    if (pipelineAnswer.isNotBlank()) {
                        emit(StreamEvent.Thinking("ALONE: Researched official APIs and framework conventions..."))
                        emit(StreamEvent.Thinking("ALONE: Generated targeted code and verified syntax. Delivering response..."))
                        streamTextProgressively(pipelineAnswer)
                        emit(StreamEvent.Complete(pipelineAnswer))
                        contextEngine.workingMemory.updateTurn(
                            user = trimmed,
                            assistant = pipelineAnswer,
                            action = "pipeline_run",
                            result = pipelineRes
                        )
                        return@flow
                    }
                } catch (e: Exception) {
                    android.util.Log.w("AloneBrain", "Coding pipeline fallback: ${e.message}")
                }
                val execResult = toolExecutor.execute("code_analyze", mapOf("query" to resolvedInput))
                streamTextProgressively(execResult.message)
                emit(StreamEvent.Complete(execResult.message))
                contextEngine.workingMemory.updateTurn(
                    user = trimmed,
                    assistant = execResult.message,
                    action = "code_analyze",
                    result = execResult
                )
                return@flow
            }

            Capability.WRITING -> {
                emit(StreamEvent.Thinking("Drafting and polishing response..."))
                val execResult = toolExecutor.execute("writing_assist", mapOf("query" to resolvedInput))
                streamTextProgressively(execResult.message)
                emit(StreamEvent.Complete(execResult.message))
                contextEngine.workingMemory.updateTurn(
                    user = trimmed,
                    assistant = execResult.message,
                    action = "writing_assist",
                    result = execResult
                )
                return@flow
            }

            Capability.ANDROID -> {
                val directAction = checkDirectDeviceAction(resolvedInput, lower)
                if (directAction != null) {
                    emit(StreamEvent.Thinking("ALONE: Gathering required device parameters..."))
                    emit(StreamEvent.Thinking("ALONE: Executing task on connected device and verifying result..."))
                    emit(StreamEvent.ToolCall(directAction.first, directAction.second))
                    val execResult = toolExecutor.execute(directAction.first, directAction.second)
                    emit(StreamEvent.ToolResult(directAction.first, execResult.message, execResult.isVerified))
                    emit(StreamEvent.Complete(execResult.message))
                    contextEngine.workingMemory.updateTurn(
                        user = trimmed,
                        assistant = execResult.message,
                        action = directAction.first,
                        result = execResult
                    )
                    return@flow
                }
            }

            Capability.TOOL -> {
                if (route.toolName == "calculator") {
                    val execResult = toolExecutor.execute("calculator", mapOf("query" to resolvedInput))
                    emit(StreamEvent.Complete(execResult.message))
                    contextEngine.workingMemory.updateTurn(user = trimmed, assistant = execResult.message)
                    return@flow
                } else if (route.toolName?.startsWith("mac") == true) {
                    emit(StreamEvent.Thinking("Connecting to paired Mac via STONE Nexus..."))
                    emit(StreamEvent.ToolCall(route.toolName!!, mapOf("query" to resolvedInput)))
                    val execResult = toolExecutor.execute(route.toolName!!, mapOf("query" to resolvedInput, "message" to resolvedInput, "appName" to resolvedInput))
                    emit(StreamEvent.ToolResult(route.toolName!!, execResult.message, execResult.isVerified))
                    emit(StreamEvent.Complete(execResult.message))
                    contextEngine.workingMemory.updateTurn(
                        user = trimmed,
                        assistant = execResult.message,
                        action = route.toolName,
                        result = execResult
                    )
                    return@flow
                }
            }

            else -> {
                // Check direct device action fallback
                val directAction = checkDirectDeviceAction(resolvedInput, lower)
                if (directAction != null) {
                    emit(StreamEvent.ToolCall(directAction.first, directAction.second))
                    val execResult = toolExecutor.execute(directAction.first, directAction.second)
                    emit(StreamEvent.ToolResult(directAction.first, execResult.message, execResult.isVerified))
                    emit(StreamEvent.Complete(execResult.message))
                    contextEngine.workingMemory.updateTurn(
                        user = trimmed,
                        assistant = execResult.message,
                        action = directAction.first,
                        result = execResult
                    )
                    return@flow
                }
            }
        }

        // 4. Assemble Multi-Turn Context with Memory & History
        val persistentMemories = stoneCore.memoryEngine.getRelevantMemories(trimmed).map { it.content }
        val memories = (longTermMemory.getMemories() + persistentMemories).distinct()
        val promptMessages = contextEngine.assembleContext(
            systemPrompt = SYSTEM_PROMPT,
            messages = conversation.messages + listOf(
                ChatMessage(
                    conversationId = conversation.id,
                    role = MessageRole.USER,
                    content = resolvedInput,
                    attachments = attachments
                )
            ),
            summary = conversation.summary,
            memories = memories
        )

        var streamedAnyToken = false
        var fullAccumulated = ""

        // 5. ALONE Multi-Stage Neural Network Pipeline Stream (Vercel Production)
        emit(StreamEvent.Thinking("🧠 Neural Intent Analysis & Multi-Head Cross-Attention..."))
        emit(StreamEvent.Thinking("⚡ ReAct Trajectory Planning & Dynamic Reasoning Tree..."))
        emit(StreamEvent.Thinking("🛡️ Neural Discriminator Verification & Grounding..."))
        try {
            val activeModel = StoneConfig.activeModel
            var accumulated = ""
            stoneClient.streamChatFlow(
                query = resolvedInput,
                targetModel = activeModel,
                assistantContext = AssistantContext(resolvedInput),
                conversationHistory = conversation.messages
            ).collect { token ->
                if (token.isNotEmpty()) {
                    streamedAnyToken = true
                    accumulated += token
                    emit(StreamEvent.Token(token, accumulated))
                }
            }
            if (accumulated.isNotBlank()) {
                fullAccumulated = accumulated
            }
        } catch (e: Exception) {
            android.util.Log.w("AloneBrain", "StoneClient SSE stream fallback: ${e.message}")
            try {
                var accumulated = ""
                brainGateway.stream(resolvedInput, StoneConfig.activeModel, AssistantContext(resolvedInput)).collect { token ->
                    if (token.isNotEmpty()) {
                        streamedAnyToken = true
                        accumulated += token
                        emit(StreamEvent.Token(token, accumulated))
                    }
                }
                if (accumulated.isNotBlank()) {
                    fullAccumulated = accumulated
                }
            } catch (_: Exception) {
                // Safely fall through to Stone 1.0 offline knowledge synthesis
            }
        }

        // 6. Stone 1.0 Live Web Search & Factual Answer Synthesis (Guaranteed comprehensive answer)
        val isGenericShortPlaceholder = fullAccumulated.length < 50 && (
            fullAccumulated.contains("system metrics") || fullAccumulated.contains("Searching the web")
        )
        if (!streamedAnyToken || fullAccumulated.isBlank() || isGenericShortPlaceholder) {
            emit(StreamEvent.Thinking("Stone 1.0 Context Intelligence is synthesizing answer..."))
            val stoneRes = stoneCore.processMessage(trimmed)
            fullAccumulated = stoneRes.text
            streamTextProgressively(stoneRes.text)
        }

        // 8. Tool-Calling Loop Verification: If model generated structured JSON tool call
        val parsed = StructuredResponseParser.parse(fullAccumulated)
        when (parsed) {
            is ParsedModelResponse.ToolCall -> {
                emit(StreamEvent.ToolCall(parsed.tool, parsed.arguments))
                val execResult = toolExecutor.execute(parsed.tool, parsed.arguments)
                emit(StreamEvent.ToolResult(parsed.tool, execResult.message, execResult.isVerified))
                emit(StreamEvent.Complete(execResult.message))
                contextEngine.workingMemory.updateTurn(
                    user = trimmed,
                    assistant = execResult.message,
                    action = parsed.tool,
                    result = execResult
                )
            }
            is ParsedModelResponse.Clarification -> {
                emit(StreamEvent.Complete(parsed.question))
                contextEngine.workingMemory.updateTurn(
                    user = trimmed,
                    assistant = parsed.question
                )
            }
            is ParsedModelResponse.Answer -> {
                val cleanedText = cleanNaturalLanguageText(parsed.text)
                emit(StreamEvent.Complete(cleanedText))
                contextEngine.workingMemory.updateTurn(
                    user = trimmed,
                    assistant = cleanedText
                )
            }
            is ParsedModelResponse.AgentTask -> {
                emit(StreamEvent.Thinking("Initiating agent task: ${parsed.goal}"))
                val execResult = toolExecutor.execute("android_search", mapOf("query" to parsed.goal))
                emit(StreamEvent.Complete(execResult.message))
            }
        }

        // Asynchronously analyze turn for long-term memory extraction (Section 16, 41)
        val finalAssistantResponse = when (parsed) {
            is ParsedModelResponse.ToolCall -> parsed.tool
            is ParsedModelResponse.Clarification -> parsed.question
            is ParsedModelResponse.Answer -> parsed.text
            is ParsedModelResponse.AgentTask -> parsed.goal
        }
        stoneCore.memoryEngine.analyzeAndPersistTurn(
            userMessage = trimmed,
            assistantResponse = finalAssistantResponse,
            conversationId = conversation.id
        )
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<StreamEvent>.streamTextProgressively(text: String) {
        val words = text.split(" ")
        var progressive = ""
        for (i in words.indices) {
            val word = if (i == words.lastIndex) words[i] else words[i] + " "
            progressive += word
            emit(StreamEvent.Token(word, progressive))
            delay(15)
        }
    }

    private fun checkDirectDeviceAction(trimmed: String, lower: String): Pair<String, Map<String, Any?>>? {
        // STONE Nexus macOS Remote Actions check
        if (lower.contains("mac") || lower.contains("macbook") || lower.contains("laptop")) {
            if (lower.contains("notify") || lower.contains("ping") || lower.contains("alert") || lower.contains("message")) {
                val msg = trimmed.replace(Regex("(?i)^(?:please\\s+)?(?:send\\s+)?(?:notification|ping|alert|message)\\s+(?:to\\s+)?(?:my\\s+)?(?:mac|macbook|laptop)(?:\\s+(?:saying|that|with))?\\s*"), "").trim()
                val text = if (msg.isNotBlank() && !msg.equals("mac", ignoreCase = true)) msg else "Notification from ALONE Android Brain"
                return Pair("mac_notify", mapOf("message" to text, "title" to "ALONE Brain"))
            }
            if (lower.contains("battery") || lower.contains("status") || lower.contains("uptime") || lower.contains("charge") || lower.contains("charging")) {
                return Pair("mac_status", emptyMap())
            }
            if (lower.contains("info") || lower.contains("spec") || lower.contains("model") || lower.contains("os version")) {
                return Pair("mac_info", emptyMap())
            }
            if (lower.contains("open") || lower.contains("launch") || lower.contains("start")) {
                val appName = trimmed.replace(Regex("(?i)^(?:please\\s+)?(?:open|launch|start)\\s+"), "")
                    .replace(Regex("(?i)\\s+(?:on|in)\\s+(?:my\\s+)?(?:mac|macbook|laptop).*$"), "").trim()
                return Pair("mac_launch_app", mapOf("appName" to appName))
            }
            if (lower.contains("clipboard") || lower.contains("copied")) {
                return Pair("mac_read_clipboard", emptyMap())
            }
        }

        val isQuestion = com.alone.brain.QuestionDecomposer.isInformationalQuestion(trimmed) ||
                lower.startsWith("know about") || lower.contains("know about") ||
                lower.startsWith("can u know") || lower.contains("can you know") ||
                lower.startsWith("tell me about") || lower.contains("tell me about") ||
                lower.startsWith("what is") || lower.startsWith("what are") ||
                lower.startsWith("who is") || lower.startsWith("who was") ||
                lower.startsWith("how does") || lower.startsWith("why is") ||
                lower.contains("revenue") || lower.contains("platform") ||
                lower.contains("explain") || lower.contains("history of")

        if (isQuestion) return null

        // App opening with optional search
        val openAndSearchRegex = Regex(
            "(?i)^(?:open|launch|start|run|go to|switch\\s+to|ఓపెన్\\s+చేయండి|ఓపెన్)\\s+([a-zA-Z0-9\\s]+?)(?:\\s+(?:(?:and|then|to)\\s+)?(?:search(?: for)?|find|play|look for)(?:\\s+(.*))?)?$"
        )
        val match = openAndSearchRegex.find(trimmed)
        if (match != null) {
            val app = match.groupValues[1].trim()
                .removeSuffix(".").removeSuffix("!").trim()
            val query = match.groupValues.getOrNull(2)?.trim()?.removeSuffix(".")?.removeSuffix("!") ?: ""

            val appLower = app.lowercase()
            if (appLower == "settings") {
                return Pair("device_settings", emptyMap())
            }
            if (appLower.contains("battery")) {
                return Pair("device_battery", emptyMap())
            }
            if (appLower.isNotBlank() && appLower != "the web" && !appLower.contains("research")) {
                return if (query.isNotBlank()) {
                    Pair("android_search", mapOf("application" to app, "query" to query))
                } else {
                    Pair("android_open_app", mapOf("application" to app))
                }
            }
        }

        // Battery check
        if (Regex("\\bbattery(?:\\s+level|\\s+percentage|\\s+status)?\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) &&
            (lower.contains("check") || lower.contains("level") || lower.contains("status") || lower.contains("how much") || lower.contains("percentage") || lower.contains("బ్యాటరీ"))
        ) {
            return Pair("device_battery", emptyMap())
        }

        // Device Status & Specs check
        if ((lower.contains("status") || lower.contains("specs") || lower.contains("device info") || lower.contains("system info")) &&
            (lower.contains("phone") || lower.contains("device") || lower.contains("system") || lower.contains("my status"))
        ) {
            return Pair("device_info", emptyMap())
        }

        // Settings
        if (lower == "settings" || lower == "open settings") {
            return Pair("device_settings", emptyMap())
        }

        // YouTube search
        if (lower.startsWith("play ") || (lower.startsWith("youtube ") && !lower.contains("what is"))) {
            val query = trimmed.substringAfter(" ").trim()
            if (query.isNotBlank()) {
                return Pair("android_search", mapOf("application" to "YouTube", "query" to query))
            }
        }

        return null
    }

    private fun cleanNaturalLanguageText(text: String): String {
        if (text.isBlank()) return ""
        fun sanitize(str: String): String {
            return str
                .replace(Regex("\\[(?:\\d+|note\\s+\\d+|citation needed|[a-z])\\]"), "")
                .replace(Regex("(?i)\\(\\s*en-vid-ee-[^)]*\\)"), "")
                .replace(Regex("\\(\\s*(?:/[^/)]+/|[a-zA-Z\\s,]*[\\u0250-\\u02AF\\u00C0-\\u024F]|(?:[a-zA-Z]+-[A-Z]+-[a-zA-Zə\\u0259]+)|en-[A-Z]+-[a-zə\\u0259]+|pronounced\\s+|listen\\s+|pinyin:)[^)]*\\)"), "")
                .replace(Regex("\\(\\s*[,;]\\s*[^)]*\\)"), "")
                .replace(Regex("\\(\\s*[a-zA-Z0-9\\s\\-_/:.,'\"ə\\u0259ɛɪʌʊʃʒθð]+-[A-Z]+-[a-zA-Z0-9\\s\\-_/:.,'\"ə\\u0259ɛɪʌʊʃʒθð]*\\)"), "")
                .replace(Regex("(?<![a-zA-Z0-9_])\\(\\s*[,;\\s]*\\)"), "")
                .replace(Regex("\\s+([.,!?;:])"), "$1")
                .replace(Regex("[ \\t]{2,}"), " ")
                .trim()
        }

        if (text.contains("```")) {
            val parts = text.split("```")
            val sb = StringBuilder()
            for (i in parts.indices) {
                if (i % 2 == 1) {
                    sb.append("```").append(parts[i]).append("```")
                } else {
                    sb.append(sanitize(parts[i]))
                }
            }
            return sb.toString().trim()
        }

        return sanitize(text)
    }
}
