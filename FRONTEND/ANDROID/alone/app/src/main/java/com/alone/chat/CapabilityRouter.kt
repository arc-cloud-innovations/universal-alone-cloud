package com.alone.chat

enum class Capability {
    CHAT,
    KNOWLEDGE,
    SEARCH,
    RESEARCH,
    VISION,
    CODING,
    WRITING,
    VOICE,
    TOOL,
    ANDROID,
    NEURAL_CHAIN
}

data class CapabilityRouteResult(
    val primaryCapability: Capability,
    val requiresTools: Boolean,
    val toolName: String? = null,
    val confidence: Float = 0.95f,
    val reasoning: String
)

/**
 * Unified Capability Router for ALONE Chatbot.
 * Inspects user request, attachments, memory state, and determines the primary execution path.
 */
object CapabilityRouter {

    private val GREETING_TRIGGERS = setOf(
        "hello", "hi", "hey", "good morning", "good evening", "good afternoon",
        "how are you", "who are you", "what can you do", "నమస్కారం", "బాగున్నారా"
    )

    private val ANDROID_OPEN_AND_SEARCH_REGEX = Regex(
        "(?i)^\\s*(?:open|launch|start|run|go to|switch\\s+to|ఓపెన్\\s+చేయండి|ఓపెన్)\\s+([a-zA-Z0-9\\s]+?)(?:\\s+(?:and|then|to)\\s+(?:search(?: for)?|find|play|look for)(?:\\s+(.*))?)?$"
    )
    private val ANDROID_DEVICE_KEYWORD_REGEX = Regex(
        "\\b(battery|flashlight|torch|wifi|bluetooth|volume|brightness|settings|storage|ram|cpu|బ్యాటరీ|ఫ్లాష్‌లైట్)\\b",
        RegexOption.IGNORE_CASE
    )
    private val ANDROID_ACCESSIBILITY_KEYWORDS = setOf(
        "click", "tap", "scroll down", "scroll up", "type", "press back", "go home"
    )

    private val RESEARCH_TRIGGERS = setOf(
        "research", "deep research", "detailed research", "investigate",
        "compare and analyze", "comprehensive analysis", "compare deeply"
    )

    private val SEARCH_TRIGGERS = setOf(
        "latest", "today", "news", "current", "release date", "price of",
        "who won", "score of", "weather", "search for", "find online",
        "revenue", "earnings", "valuation", "last year", "this year", "market cap",
        "stock price", "net worth", "financials", "statistics", "employee", "employees",
        "headcount", "workforce", "staff", "how many people work", "how many employees",
        "number of employees", "ceo of", "founder of", "who founded", "headquarters of",
        "who is", "who was", "where is", "when was", "what is", "what are", "how does",
        "which", "which are", "which is", "which one", "popular in", "best in", "used in",
        "programming language", "programming languages", "languages in ai", "languages for ai",
        "how much", "tell me about", "details of", "history of", "features of",
        "definition", "defination", "meaning of", "define", "concept of", "rag", "rag ai", "retrieval augmented",
        "google ceo", "ceo", "give more information", "more information", "more details", "give more details",
        "deep information", "deep details", "gemini", "gemini ai", "chatgpt", "claude", "llama",
        "tell me more", "about the person", "the person", "biography", "career", "background", "education"
    )

    private val CODING_KEYWORDS = setOf(
        "code", "kotlin", "java", "python", "javascript", "typescript", "dart",
        "function", "class", "coroutine", "async", "algorithm", "debug",
        "refactor", "compiler", "sql", "bug", "script", "regex", "api"
    )

    private val WRITING_KEYWORDS = setOf(
        "write an email", "write email", "draft an email", "proposal", "essay",
        "rewrite", "proofread", "make this professional", "make this formal",
        "summarize this", "translate to telugu", "translate to english",
        "shorten this", "expand this"
    )

    fun route(
        userMessage: String,
        hasAttachments: Boolean = false,
        hasImages: Boolean = false,
        isVoiceInput: Boolean = false
    ): CapabilityRouteResult {
        val trimmed = userMessage.trim()
        val decomposed = com.alone.brain.QuestionDecomposer.decompose(trimmed)
        val normalized = decomposed.normalizedQuery
        val lower = normalized.lowercase()

        // 1. Vision modality check
        if (hasImages || lower.contains("look at this image") || lower.contains("what is in this screenshot")) {
            return CapabilityRouteResult(
                primaryCapability = Capability.VISION,
                requiresTools = true,
                toolName = "vision_analyze",
                reasoning = "Visual input or screenshot detected requiring OCR and image analysis."
            )
        }

        // 2. Questions / Knowledge Check to prevent false device control actions
        val isQuestion = decomposed.isInformational ||
                lower.startsWith("know about") || lower.contains("know about") ||
                lower.startsWith("can u know") || lower.contains("can you know") ||
                lower.startsWith("tell me about") || lower.contains("tell me about") ||
                lower.startsWith("what is") || lower.startsWith("what are") ||
                lower.startsWith("who is") || lower.startsWith("who was") ||
                lower.startsWith("which") || lower.contains("which ") ||
                lower.startsWith("how does") || lower.startsWith("why is") ||
                lower.startsWith("i want") || lower.startsWith("i need") ||
                lower.startsWith("how many") || lower.contains("how many") ||
                lower.contains("number of") || lower.contains("employee") ||
                lower.contains("revenue") || lower.contains("platform") ||
                lower.contains("explain") || lower.contains("history of") ||
                lower.contains("programming language") || lower.contains("popular in") ||
                lower.contains("give more information") || lower.contains("more information") ||
                lower.contains("the person") || lower.contains("ceo") ||
                com.alone.brain.person.PersonProfileRegistry.isPersonQuery(trimmed)

        // 2.5. macOS / STONE Nexus Remote Commands
        val isMac = lower.contains("mac") || lower.contains("macbook") || lower.contains("laptop") ||
                lower.startsWith("on mac") || lower.endsWith("on mac") || lower.contains("on my mac")
        if (isMac) {
            // Audio & Volume
            if (lower.contains("mute") && !lower.contains("unmute")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_volume_mute",
                    reasoning = "Mute audio on paired Mac."
                )
            }
            if (lower.contains("unmute")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_volume_unmute",
                    reasoning = "Unmute audio on paired Mac."
                )
            }
            if (lower.contains("volume") || lower.contains("sound level")) {
                val hasNumber = Regex("\\d+").containsMatchIn(lower)
                val isSet = lower.contains("set") || lower.contains("change") || lower.contains("to ") || hasNumber
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = if (isSet) "mac_volume_set" else "mac_volume_get",
                    reasoning = "Manage audio volume on paired Mac."
                )
            }

            // Media Playback
            if (lower.contains("play") || lower.contains("pause") || lower.contains("next track") ||
                lower.contains("previous track") || lower.contains("next song") || lower.contains("previous song") ||
                lower.contains("skip song") || lower.contains("skip track") || lower.contains("resume song") ||
                lower.contains("stop music") || lower.contains("toggle playback")) {
                val mediaTool = when {
                    lower.contains("next") || lower.contains("skip") -> "mac_media_next"
                    lower.contains("previous") || lower.contains("back") -> "mac_media_previous"
                    else -> "mac_media_play_pause"
                }
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = mediaTool,
                    reasoning = "Control media playback on paired Mac."
                )
            }

            // Lock / Sleep / Power
            if (lower.contains("lock")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_lock",
                    reasoning = "Lock screen on paired Mac."
                )
            }
            if (lower.contains("sleep")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_sleep",
                    reasoning = "Put paired Mac to sleep."
                )
            }
            if (lower.contains("restart") || lower.contains("reboot")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_restart",
                    reasoning = "Restart paired Mac."
                )
            }
            if (lower.contains("shutdown") || lower.contains("power off")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_shutdown",
                    reasoning = "Shutdown paired Mac."
                )
            }

            // Speech / Voice
            if (lower.contains("say ") || lower.contains("speak ") || lower.contains("talk ") || lower.contains("tts")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_speak",
                    reasoning = "Synthesize speech on paired Mac."
                )
            }

            // Applications
            if (lower.contains("running app") || lower.contains("list app") || lower.contains("apps are running") ||
                lower.contains("active apps") || lower.contains("what apps") || lower.contains("which apps")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_list_apps",
                    reasoning = "List running user applications on paired Mac."
                )
            }
            if (lower.contains("quit") || lower.contains("close ") || lower.contains("kill ") || lower.contains("exit ")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_quit_app",
                    reasoning = "Quit application on paired Mac."
                )
            }
            if (lower.contains("open") || lower.contains("launch") || lower.contains("start")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_launch_app",
                    reasoning = "Remotely launch application on paired Mac."
                )
            }

            // Clipboard
            if (lower.contains("clipboard") || lower.contains("copied")) {
                val isWrite = lower.contains("copy to") || lower.contains("write to") || lower.contains("set clipboard")
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = if (isWrite) "mac_write_clipboard" else "mac_read_clipboard",
                    reasoning = "Access clipboard on paired Mac."
                )
            }

            // Notifications
            if (lower.contains("notify") || lower.contains("ping") || lower.contains("alert") || lower.contains("send message")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_notify",
                    reasoning = "Send remote notification to paired Mac via STONE Nexus."
                )
            }

            // System Status & Hardware Info
            if (lower.contains("battery") || lower.contains("status") || lower.contains("uptime") ||
                lower.contains("ram") || lower.contains("memory") || lower.contains("charge") || lower.contains("charging")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_status",
                    reasoning = "Query system diagnostics and battery on paired Mac."
                )
            }
            if (lower.contains("info") || lower.contains("spec") || lower.contains("model") || lower.contains("os version")) {
                return CapabilityRouteResult(
                    primaryCapability = Capability.TOOL,
                    requiresTools = true,
                    toolName = "mac_info",
                    reasoning = "Retrieve hardware specifications and OS details from paired Mac."
                )
            }
        }

        // 2.55. Call Notifications, Answer/End Call & Autonomous Auto Mode
        if (lower.contains("auto mode") || lower.contains("answer the call") || lower.contains("answer call") ||
            lower.contains("pick up the call") || lower.contains("end the call") || lower.contains("end call") ||
            lower.contains("reject the call") || lower.contains("decline call") ||
            lower.contains("tell caller") || lower.contains("inform caller") ||
            lower.contains("if anyone calls") || lower.contains("answer and tell") || lower.contains("answer and inform")) {
            val callTool = when {
                (lower.contains("turn off") || lower.contains("disable") || lower.contains("stop")) &&
                    lower.contains("auto mode") -> "call_auto_mode_off"
                lower.contains("auto mode") || lower.contains("tell caller") || lower.contains("inform caller") ||
                    lower.contains("if anyone calls") || lower.contains("answer and tell") ||
                    lower.contains("answer and inform") -> "call_auto_mode"
                lower.contains("answer") || lower.contains("pick up") -> "call_answer"
                else -> "call_end"
            }
            return CapabilityRouteResult(
                primaryCapability = Capability.TOOL,
                requiresTools = true,
                toolName = callTool,
                reasoning = "Control Call Notifications / Auto Mode on device."
            )
        }

        val isExplicitGitHub = (lower.contains("github") || lower.contains("repo") || lower.contains("repos") ||
                lower.contains("repository") || lower.contains("repositories") || lower.contains("pull request") ||
                lower.contains("issue") || lower.contains("issues") || lower.contains("branch") || lower.contains("branches") ||
                lower.contains(" pr ") || lower.endsWith(" pr") || lower.startsWith("pr ") || lower.contains("prs") ||
                lower.contains("git tree") || lower.contains("git file") || lower.contains("inspect workspace") ||
                lower.contains("arc-cloud") || lower.contains("navya-ai-agent") || lower.contains("cloud task") ||
                lower.contains("ugce") || lower.contains("control engine") ||
                lower.contains("past and present") || lower.contains("rag memory") ||
                lower.contains("memory history") || lower.contains("analyze history") ||
                lower.contains("rag predict") || lower.contains("forecast outcome") ||
                lower.contains("predict outcome") ||
                lower.contains("commit") || lower.contains("commits")) &&
                !lower.contains("what is github") && !lower.contains("who owns github") && !lower.contains("how to install git")


        // 3. Android Device Actions (only when not a question about an app/topic)
        if (!isQuestion && ANDROID_OPEN_AND_SEARCH_REGEX.containsMatchIn(trimmed)) {
            val match = ANDROID_OPEN_AND_SEARCH_REGEX.find(trimmed)
            if (match != null) {
                val app = match.groupValues[1].trim().removeSuffix(".").removeSuffix("!")
                val queryParam = match.groupValues.getOrNull(2)?.trim()?.removeSuffix(".")?.removeSuffix("!") ?: ""
                if (app.isNotBlank() && !app.contains("the web") && !app.contains("research")) {
                    return if (queryParam.isNotBlank()) {
                        CapabilityRouteResult(
                            primaryCapability = Capability.ANDROID,
                            requiresTools = true,
                            toolName = "android_search",
                            reasoning = "Open app '$app' and search for '$queryParam'."
                        )
                    } else {
                        CapabilityRouteResult(
                            primaryCapability = Capability.ANDROID,
                            requiresTools = true,
                            toolName = "android_open_app",
                            reasoning = "Direct application launch request target: '$app'."
                        )
                    }
                }
            }
        }

        if (!isQuestion && ANDROID_DEVICE_KEYWORD_REGEX.containsMatchIn(lower) &&
            (lower.contains("check") || lower.contains("turn on") || lower.contains("turn off") ||
             lower.contains("toggle") || lower.contains("open") || lower.contains("status") ||
             lower.contains("level") || lower.contains("how much"))
        ) {
            return CapabilityRouteResult(
                primaryCapability = Capability.ANDROID,
                requiresTools = true,
                toolName = "device_info",
                reasoning = "Device hardware state adjustment or diagnostics query."
            )
        }

        if (ANDROID_ACCESSIBILITY_KEYWORDS.any { lower.contains(it) }) {
            return CapabilityRouteResult(
                primaryCapability = Capability.ANDROID,
                requiresTools = true,
                toolName = "android_click",
                reasoning = "Onscreen accessibility control action."
            )
        }

        // 2.9. Neural Chain & Multi-Stage Autonomous Reasoning
        val isNeuralChainTrigger = lower.contains("neural chain") || lower.contains("neuralchain") ||
                lower.contains("neural reasoning") || lower.contains("thought chain") ||
                (lower.contains("chain") && (lower.contains("neural") || lower.contains("reasoning") || lower.contains("step by step"))) ||
                (lower.contains("plan") && lower.contains("implement") && lower.contains("everywhere")) ||
                lower.contains("deep planning") || lower.contains("execute neural")
        if (isNeuralChainTrigger) {
            return CapabilityRouteResult(
                primaryCapability = Capability.NEURAL_CHAIN,
                requiresTools = true,
                toolName = "neural_chain_execute",
                confidence = 0.99f,
                reasoning = "Query requests autonomous multi-stage Neural Chain reasoning, step execution, and verification."
            )
        }

        // 3. Deep Research (Multi-step, structured cited report)
        if (RESEARCH_TRIGGERS.any { lower.contains(it) }) {
            return CapabilityRouteResult(
                primaryCapability = Capability.RESEARCH,
                requiresTools = true,
                toolName = "deep_research",
                reasoning = "Query requests comprehensive multi-source investigation and cited report."
            )
        }

        // 4. Fast Web Search & Definition/Knowledge Synthesis (including Person Profiles & Follow-ups)
        if (SEARCH_TRIGGERS.any { lower.contains(it) } || lower.startsWith("search ") || lower.contains("news today") ||
            decomposed.aspect.equals("Definition", ignoreCase = true) || decomposed.coreSubject.contains("rag", ignoreCase = true) ||
            com.alone.brain.person.PersonProfileRegistry.isPersonQuery(trimmed) ||
            com.alone.brain.person.PersonProfileRegistry.findProfile(trimmed) != null
        ) {
            return CapabilityRouteResult(
                primaryCapability = Capability.SEARCH,
                requiresTools = true,
                toolName = "web_search",
                reasoning = "Inquiry requires real-time knowledge retrieval and factual answer synthesis for '${decomposed.structuredTitle}'."
            )
        }

        // 5. Coding & Software Engineering
        if (CODING_KEYWORDS.any { lower.contains(it) } && (lower.contains("write") || lower.contains("fix") || lower.contains("debug") || lower.contains("explain") || lower.contains("create") || lower.contains("how to"))) {
            return CapabilityRouteResult(
                primaryCapability = Capability.CODING,
                requiresTools = false,
                toolName = "code_analyze",
                reasoning = "Programming or software engineering request requiring structured code analysis."
            )
        }

        // 6. Writing, Proofreading & Tone Shifting
        if (WRITING_KEYWORDS.any { lower.contains(it) } ||
            lower.contains("email") || lower.contains("essay") || lower.contains("proposal") ||
            lower.contains("proofread") || lower.contains("rewrite") || lower.contains("summarize this") ||
            (lower.contains("write") && (lower.contains("company") || lower.contains("letter") || lower.contains("speech") || lower.contains("story")))
        ) {
            return CapabilityRouteResult(
                primaryCapability = Capability.WRITING,
                requiresTools = false,
                toolName = "writing_assist",
                reasoning = "Text authoring, email drafting, or tone transformation workflow."
            )
        }

        // 7. General Tool actions (Calculator, math)
        if (lower.contains("calculate") || Regex("^[0-9\\s+\\-*/^().%]+$").matches(trimmed)) {
            return CapabilityRouteResult(
                primaryCapability = Capability.TOOL,
                requiresTools = true,
                toolName = "calculator",
                reasoning = "Mathematical evaluation expression."
            )
        }

        // 8. Conversational Greetings
        if (GREETING_TRIGGERS.any { lower == it || lower.startsWith("$it ") }) {
            return CapabilityRouteResult(
                primaryCapability = Capability.CHAT,
                requiresTools = false,
                reasoning = "Conversational greeting or personal assistant inquiry."
            )
        }

        // 9. Voice interaction mode
        if (isVoiceInput) {
            return CapabilityRouteResult(
                primaryCapability = Capability.VOICE,
                requiresTools = false,
                reasoning = "Voice input turn requiring synchronized concise conversational response."
            )
        }

        // 10. Deep Knowledge & Reasoning (default intellectual mode)
        return CapabilityRouteResult(
            primaryCapability = Capability.KNOWLEDGE,
            requiresTools = false,
            reasoning = "General knowledge, logical reasoning, and domain explanation."
        )
    }
}
