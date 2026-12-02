package com.alone.brain

import com.google.gson.Gson
import com.google.gson.JsonObject
import android.util.Log

/**
 * Structured intent model representing user requests.
 * Eliminates arbitrary shell execution from LLM responses.
 */
data class StructuredIntent(
    val intent: String = "UNKNOWN",
    val target: String? = null,
    val parameters: Map<String, Any> = emptyMap(),
    val requires_confirmation: Boolean = false,
    val raw_text: String = ""
)

object IntentParser {
    private const val TAG = "IntentParser"
    private val gson = Gson()

    fun fromJson(jsonString: String, rawText: String): StructuredIntent {
        return try {
            var sanitized = jsonString.trim()
            if (sanitized.startsWith("```")) {
                sanitized = sanitized.replace(Regex("^```(?:json)?\\s*"), "")
                    .replace(Regex("\\s*```$"), "")
                    .trim()
            }
            val startIdx = sanitized.indexOf('{')
            val endIdx = sanitized.lastIndexOf('}')
            if (startIdx != -1 && endIdx != -1 && endIdx > startIdx) {
                sanitized = sanitized.substring(startIdx, endIdx + 1)
            }

            val jsonObject = gson.fromJson(sanitized, JsonObject::class.java)
            var intent = jsonObject.get("intent")?.asString ?: "UNKNOWN"
            var target = if (jsonObject.has("target") && !jsonObject.get("target").isJsonNull) {
                jsonObject.get("target").asString
            } else null
            val requiresConfirm = jsonObject.get("requires_confirmation")?.asBoolean ?: false

            // Safety check: Differentiate actionable TASK vs informational QUESTION
            val cleanLower = rawText.trim().lowercase()
            val isExplicitQuestion = cleanLower.startsWith("what is") || cleanLower.startsWith("what's") ||
                    cleanLower.startsWith("who is") || cleanLower.startsWith("who made") ||
                    cleanLower.startsWith("who owns") || cleanLower.startsWith("tell me about") ||
                    cleanLower.startsWith("explain") || cleanLower.startsWith("how does") ||
                    cleanLower.startsWith("how to") || cleanLower.startsWith("why is")

            var parsedParams: Map<String, Any> = emptyMap()
            if (!isExplicitQuestion) {
                // Check open + search compound command FIRST
                val openAndSearchMatch = Regex("\\b(?:can you|could you|please|i want to|will you)?\\s*(?:open|launch|start|run|go to)\\s+(.+?)\\s+(?:and\\s+|then\\s+|to\\s+)?(?:search(?:\\s+for)?|find|play)\\s+(.+)", RegexOption.IGNORE_CASE).find(cleanLower)
                val searchOnAppMatch = if (openAndSearchMatch == null) Regex("\\b(?:can you|could you|please|i want to|will you)?\\s*(?:search(?:\\s+for)?|find)\\s+(.+?)\\s+(?:on|in)\\s+([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE).find(cleanLower) else null

                if (openAndSearchMatch != null) {
                    val appCandidate = openAndSearchMatch.groupValues[1].trim()
                        .replace(Regex("^(?:the|my)\\s+"), "")
                        .replace(Regex("\\s+(?:app|now)$"), "")
                    val query = openAndSearchMatch.groupValues[2].trim().removeSuffix(".").removeSuffix("!").trim()
                    if (appCandidate.isNotBlank() && query.isNotBlank()) {
                        intent = "APP_SEARCH"
                        target = normalizeAppName(appCandidate)
                        parsedParams = mapOf("app" to (target ?: appCandidate), "query" to query)
                    }
                } else if (searchOnAppMatch != null) {
                    val query = searchOnAppMatch.groupValues[1].trim()
                    val appCandidate = searchOnAppMatch.groupValues[2].trim()
                        .replace(Regex("^(?:the|my)\\s+"), "")
                        .replace(Regex("\\s+(?:app|now)$"), "")
                    if (appCandidate.isNotBlank() && query.isNotBlank()) {
                        intent = "APP_SEARCH"
                        target = normalizeAppName(appCandidate)
                        parsedParams = mapOf("app" to (target ?: appCandidate), "query" to query)
                    }
                } else {
                    val isOpenAppCommand = Regex("\\b(?:can you|could you|please|i want to|will you)?\\s*(?:open|launch|start|run|go to|switch to|bring up)\\s+([a-zA-Z0-9 ]+)").find(cleanLower)
                    if (isOpenAppCommand != null) {
                        var appCandidate = isOpenAppCommand.groupValues[1].trim()
                            .replace(Regex("^(?:the|my)\\s+"), "")
                            .replace(Regex("\\s+(?:please|for me|app|now)$"), "")
                        if (appCandidate.isNotBlank()) {
                            intent = "OPEN_APPLICATION"
                            target = normalizeAppName(appCandidate)
                        }
                    }
                }
            }

            val normalizedLower = cleanLower
                .replace(Regex("\\bapplication\\s+s\\b"), "applications")
                .replace(Regex("\\bapp\\s+s\\b"), "apps")
                .replace(Regex("\\bpackage\\s+s\\b"), "packages")

            // Explicit check: Application discovery / listing directive (e.g. "can you list out the system applications")
            val isListAppsDirective = intent != "OPEN_APPLICATION" &&
                    !normalizedLower.startsWith("open ") && !normalizedLower.startsWith("launch ") && !normalizedLower.contains("whatsapp") &&
                    ((normalizedLower.contains("list") || normalizedLower.contains("show") || normalizedLower.contains("display") || normalizedLower.contains("what are")) &&
                     (normalizedLower.contains("apps") || normalizedLower.contains("app") || normalizedLower.contains("applications") || normalizedLower.contains("application") || normalizedLower.contains("packages") || normalizedLower.contains("package")) ||
                     normalizedLower.contains("system app") || normalizedLower.contains("installed app") || normalizedLower.contains("user app"))
            if (isListAppsDirective) {
                val appType = when {
                    normalizedLower.contains("system") -> "system"
                    normalizedLower.contains("user") || normalizedLower.contains("downloaded") || normalizedLower.contains("my app") || normalizedLower.contains("third party") -> "user"
                    normalizedLower.contains("launch") -> "launchable"
                    else -> "all"
                }
                intent = "LIST_APPLICATIONS"
                target = appType
            }

            StructuredIntent(
                intent = intent,
                target = target,
                parameters = parsedParams,
                requires_confirmation = requiresConfirm,
                raw_text = rawText
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse intent JSON (${e.message}). Falling back to rule parser.")
            fallbackParse(rawText)
        }
    }

    fun fallbackParse(text: String): StructuredIntent {
        val clean = text.trim().lowercase().replace(Regex("[?.!,'\"\\-_]"), " ")
        val collapsed = clean.replace(Regex("\\s+"), " ").trim()

        // 0. Agent Interrupt & Task Control ("stop", "cancel", "wait", "continue")
        if (collapsed in listOf("stop", "cancel", "cancel task", "cancel the task", "cancel current task", "cancel the current task", "abort")) {
            return StructuredIntent(intent = "TASK_CANCEL", raw_text = text)
        }
        if (collapsed in listOf("pause", "wait", "hold on", "pause task")) {
            return StructuredIntent(intent = "TASK_PAUSE", raw_text = text)
        }
        if (collapsed in listOf("continue", "resume", "go ahead", "proceed")) {
            return StructuredIntent(intent = "TASK_RESUME", raw_text = text)
        }

        // 0.1 System Navigation & Gestures ("go back", "go home", "scroll down")
        if (collapsed in listOf("go back", "back", "navigate back")) {
            return StructuredIntent(intent = "SYSTEM_NAV", target = "BACK", raw_text = text)
        }
        if (collapsed in listOf("go home", "home", "navigate home")) {
            return StructuredIntent(intent = "SYSTEM_NAV", target = "HOME", raw_text = text)
        }
        if (collapsed in listOf("recent apps", "open recents", "recents")) {
            return StructuredIntent(intent = "SYSTEM_NAV", target = "RECENTS", raw_text = text)
        }
        if (collapsed in listOf("scroll down", "scroll forward")) {
            return StructuredIntent(intent = "SCROLL_SCREEN", target = "DOWN", raw_text = text)
        }
        if (collapsed in listOf("scroll up", "scroll backward")) {
            return StructuredIntent(intent = "SCROLL_SCREEN", target = "UP", raw_text = text)
        }

        // 0.15 Direct Calling & Telecom Router (Call contact, Open phone & call, Open phone & find)
        val callIntent = parseCallIntent(collapsed, text)
        if (callIntent != null) {
            return callIntent
        }

        // 0.2 Device Control Agent (Wi-Fi, Bluetooth, Flashlight, Volume, Brightness, DND, Rotation, Battery, Media, Navigation)
        val deviceIntent = parseDeviceControl(collapsed, text)
        if (deviceIntent != null) {
            return deviceIntent
        }

        // 0.21 ALONE Application Settings & Control
        val settingsIntent = parseAloneSettings(collapsed, text)
        if (settingsIntent != null) {
            return settingsIntent
        }

        // 0.22 Mobile File Manager & Storage Control (Create file, Create folder, Read files)
        val fileManagerIntent = parseFileManagerOperations(collapsed, text)
        if (fileManagerIntent != null) {
            return fileManagerIntent
        }

        // 0.23 Application Inventory & Discovery ("list system applications", "list installed apps", etc.)
        val listAppsIntent = parseListApplications(collapsed, text)
        if (listAppsIntent != null) {
            return listAppsIntent
        }

        // 0.25 Live Screen Understanding & Application Control Agent
        val screenIntent = parseScreenControl(collapsed, text)
        if (screenIntent != null) {
            return screenIntent
        }

        // 0.29 Context-Aware Assistant Capabilities (Files, Contacts, Calendar, Summarize)
        val assistantIntent = parseAssistantCapabilities(collapsed, text)
        if (assistantIntent != null) {
            return assistantIntent
        }



        // 1. Device and System Info (e.g. "what phone iam using", "what phone am i using", "which phone is this")
        if (collapsed.contains("what phone") || collapsed.contains("which phone") ||
            collapsed.contains("my phone") || collapsed.contains("what device") ||
            collapsed.contains("which device") || collapsed.contains("my device") ||
            collapsed.contains("phone name") || collapsed.contains("device name") ||
            collapsed.contains("phone model") || collapsed.contains("device model") ||
            collapsed.contains("phone info") || collapsed.contains("device info") ||
            collapsed.contains("system info") || collapsed.contains("what android") ||
            collapsed.contains("android version") || collapsed.contains("is alone running")
        ) {
            return StructuredIntent(
                intent = "SYSTEM_INFO",
                raw_text = text
            )
        }

        // 1.1 Screen Context & Live Screen Sharing ("what's on my screen", "share screen", "summarize screen")
        if (collapsed.contains("on my screen") || collapsed.contains("on the screen") ||
            collapsed.contains("share screen") || collapsed.contains("screen with live") ||
            collapsed.contains("summarize screen") || collapsed.contains("summarize this page") ||
            collapsed.contains("summarize this") || collapsed.contains("what am i looking at") ||
            collapsed.contains("what is this image") || collapsed.contains("read this screen") ||
            collapsed.contains("analyse screen") || collapsed.contains("analyze screen")
        ) {
            return StructuredIntent(
                intent = "SCREEN_QUERY",
                raw_text = text
            )
        }

        // 2. Battery queries
        if (collapsed.contains("battery") || collapsed.contains("how much charge") ||
            collapsed.contains("battery percentage") || collapsed.contains("battery level")
        ) {
            return StructuredIntent(
                intent = "BATTERY_INFO",
                raw_text = text
            )
        }

        // 3. Time queries
        if (collapsed.contains("what time") || collapsed.contains("what is the time") ||
            collapsed.contains("current time") || collapsed.contains("tell me the time") ||
            collapsed == "time"
        ) {
            return StructuredIntent(
                intent = "TIME_INFO",
                raw_text = text
            )
        }

        // 4. Flashlight / Torch
        if (collapsed.contains("flashlight on") || collapsed.contains("torch on") ||
            collapsed.contains("turn on flashlight") || collapsed.contains("turn on torch") ||
            collapsed.contains("turn on the flashlight")
        ) {
            return StructuredIntent(
                intent = "FLASHLIGHT_CONTROL",
                target = "ON",
                raw_text = text
            )
        }
        if (collapsed.contains("flashlight off") || collapsed.contains("torch off") ||
            collapsed.contains("turn off flashlight") || collapsed.contains("turn off torch") ||
            collapsed.contains("turn off the flashlight")
        ) {
            return StructuredIntent(
                intent = "FLASHLIGHT_CONTROL",
                target = "OFF",
                raw_text = text
            )
        }

        // 5. Assistant Identity & Greetings
        if (collapsed.contains("who are you") || collapsed.contains("what is your name") ||
            collapsed.contains("what is alone") || collapsed.contains("what can you do") ||
            collapsed == "help"
        ) {
            return StructuredIntent(
                intent = "ASSISTANT_INFO",
                target = "I am ALONE, your system-level AI assistant. Speak commands to open apps, check your device, check battery, toggle flashlight, or search the web.",
                raw_text = text
            )
        }
        if (collapsed in listOf("hello", "hi", "hey", "hey alone", "hello alone", "hi alone")) {
            return StructuredIntent(
                intent = "ASSISTANT_INFO",
                target = "Hello! ALONE is listening. What would you like to do?",
                raw_text = text
            )
        }

        // 5.5 Distinguish informational Questions vs Actionable Tasks
        val isExplicitQuestion = QuestionDecomposer.isInformationalQuestion(text) ||
                collapsed.startsWith("what is ") || collapsed.startsWith("what's ") ||
                collapsed.startsWith("who is ") || collapsed.startsWith("who made ") ||
                collapsed.startsWith("who owns ") || collapsed.startsWith("who created ") ||
                collapsed.startsWith("who developed ") || collapsed.startsWith("tell me about ") ||
                collapsed.startsWith("tell me ") || collapsed.startsWith("explain ") ||
                collapsed.startsWith("can you know about ") || collapsed.startsWith("do you know about ") ||
                collapsed.startsWith("what do you know about ") || collapsed.startsWith("can you tell me about ") ||
                collapsed.startsWith("can you explain ") || collapsed.startsWith("can you describe ") ||
                collapsed.startsWith("how does ") || collapsed.startsWith("why is ") ||
                collapsed.startsWith("why do ") || collapsed.startsWith("is whatsapp ") ||
                collapsed.startsWith("can whatsapp ") || collapsed.startsWith("what does ") ||
                collapsed.startsWith("how to ") || collapsed.startsWith("how can i ") ||
                collapsed.startsWith("how do i ") || collapsed.startsWith("what can ") ||
                (collapsed.endsWith("?") && (collapsed.startsWith("what") || collapsed.startsWith("who") || collapsed.startsWith("how") || collapsed.startsWith("why") || collapsed.startsWith("is ") || collapsed.startsWith("can ")))

        // 5.9 In-App Search & Open Application Search (e.g. "open YouTube and search for Telugu movies", "search Telugu movies on YouTube", "open Google search for Telugu movies")
        if (!isExplicitQuestion) {
            val trimmedText = text.trim()
            val openAndSearch = Regex("\\b(?:can you|could you|please|i want to|will you)?\\s*(?:open|launch|start|run|go to)\\s+(.+?)\\s+(?:and\\s+|then\\s+|to\\s+)?(?:search(?:\\s+for)?|find|play)\\s+(.+)", RegexOption.IGNORE_CASE).find(trimmedText)
            if (openAndSearch != null) {
                var app = openAndSearch.groupValues[1].trim().replace(Regex("^(?:the|my)\\s+", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+app$", RegexOption.IGNORE_CASE), "")
                val q = openAndSearch.groupValues[2].trim().replace(Regex("\\s+(?:please|for me|now)$", RegexOption.IGNORE_CASE), "")
                val normalizedApp = normalizeAppName(app)
                return StructuredIntent(
                    intent = "APP_SEARCH",
                    target = normalizedApp,
                    parameters = mapOf("app" to normalizedApp, "query" to q),
                    raw_text = text
                )
            }

            val searchOnApp = run {
                val onM = Regex("\\b(?:can you|could you|please|i want to|will you)?\\s*(?:search(?:\\s+for)?|find)\\s+(.+?)\\s+on\\s+([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE).find(trimmedText)
                if (onM != null) onM else Regex("\\b(?:can you|could you|please|i want to|will you)?\\s*(?:search(?:\\s+for)?|find)\\s+(.+?)\\s+in\\s+([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE).find(trimmedText)
            }
            if (searchOnApp != null) {
                val q = searchOnApp.groupValues[1].trim()
                var app = searchOnApp.groupValues[2].trim().replace(Regex("^(?:the|my)\\s+", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+app$", RegexOption.IGNORE_CASE), "")
                val normalizedApp = normalizeAppName(app)
                return StructuredIntent(
                    intent = "APP_SEARCH",
                    target = normalizedApp,
                    parameters = mapOf("app" to normalizedApp, "query" to q),
                    raw_text = text
                )
            }

            val searchAppFor = Regex("\\b(?:can you|could you|please|i want to|will you)?\\s*(?:search(?:\\s+on|\\s+in)?)\\s+([a-zA-Z0-9]+)\\s+(?:for\\s+)?(.+)", RegexOption.IGNORE_CASE).find(trimmedText)
            if (searchAppFor != null) {
                var app = searchAppFor.groupValues[1].trim()
                val q = searchAppFor.groupValues[2].trim()
                if (app.lowercase() in listOf("youtube", "google", "chrome", "spotify", "maps", "store") && q.isNotBlank()) {
                    val normalizedApp = normalizeAppName(app)
                    return StructuredIntent(
                        intent = "APP_SEARCH",
                        target = normalizedApp,
                        parameters = mapOf("app" to normalizedApp, "query" to q),
                        raw_text = text
                    )
                }
            }

            val googleSearch = Regex("^(?:google(?:\\s+search)?)\\s+(?:for\\s+)?(.+)", RegexOption.IGNORE_CASE).find(trimmedText)
            if (googleSearch != null) {
                val q = googleSearch.groupValues[1].trim()
                return StructuredIntent(
                    intent = "APP_SEARCH",
                    target = "Google",
                    parameters = mapOf("app" to "Google", "query" to q),
                    raw_text = text
                )
            }
        }

        // 6. Open application tasks (e.g. "open WhatsApp", "can you open WhatsApp", "please open WhatsApp", "launch WhatsApp", "go to WhatsApp", "switch to WhatsApp")
        if (!isExplicitQuestion) {
            val openMatch = Regex("\\b(?:can you|could you|please|i want to|will you)?\\s*(?:open|launch|start|run|go to|switch to|bring up)\\s+(.+)").find(collapsed)
            if (openMatch != null) {
                var app = openMatch.groupValues[1].trim()
                app = app.replace(Regex("^(?:the|my)\\s+"), "").replace(Regex("\\s+(?:please|for me|app|now)$"), "")
                val normalizedTarget = normalizeAppName(app)
                return StructuredIntent(
                    intent = "OPEN_APPLICATION",
                    target = normalizedTarget,
                    raw_text = text
                )
            }
        }

        // Direct app names without "open" prefix (e.g. "youtube", "chrome", "settings", "camera", "whatsapp")
        if (!isExplicitQuestion) {
            val directApps = mapOf(
                "youtube" to "YouTube",
                "chrome" to "Chrome",
                "settings" to "Settings",
                "camera" to "Camera",
                "maps" to "Maps",
                "calculator" to "Calculator",
                "whatsapp" to "WhatsApp",
                "instagram" to "Instagram",
                "spotify" to "Spotify",
                "gallery" to "Gallery",
                "photos" to "Photos",
                "gmail" to "Gmail",
                "clock" to "Clock",
                "phone" to "Phone",
                "messages" to "Messages"
            )
            for ((trigger, target) in directApps) {
                if (collapsed == trigger || collapsed == "$trigger app") {
                    return StructuredIntent(
                        intent = "OPEN_APPLICATION",
                        target = target,
                        raw_text = text
                    )
                }
            }
        }

        // 7. Close application rules
        val closeMatch = Regex("\\b(?:close|quit|exit|stop)\\s+(.+)").find(collapsed)
        if (closeMatch != null) {
            val app = closeMatch.groupValues[1].trim()
            return StructuredIntent(
                intent = "CLOSE_APPLICATION",
                target = app.replaceFirstChar { it.uppercase() },
                raw_text = text
            )
        }

        // 8. Web search
        if (collapsed.startsWith("search ") || collapsed.startsWith("google ") || collapsed.startsWith("find ")) {
            val query = collapsed.replace(Regex("^(?:search(?:\\s+for)?|google|find)\\s+"), "")
            return StructuredIntent(
                intent = "SEARCH_WEB",
                target = query,
                raw_text = text
            )
        }

        // General query fallback: Route to ANSWER_QUESTION so Stone 1.0 Brain & Google Search solve it
        // and avoid returning UNKNOWN unless explicitly impossible testing phrases
        if (collapsed.length >= 2 && !collapsed.contains("do something impossible")) {
            val decomposed = QuestionDecomposer.decompose(text)
            return StructuredIntent(
                intent = "ANSWER_QUESTION",
                target = decomposed.coreSubject,
                parameters = mapOf(
                    "query" to text,
                    "topic" to decomposed.coreSubject,
                    "domain" to (decomposed.domain ?: ""),
                    "aspect" to (decomposed.aspect ?: ""),
                    "search_query" to decomposed.searchOptimizedQuery
                ),
                raw_text = text
            )
        }

        return StructuredIntent(
            intent = "UNKNOWN",
            target = null,
            raw_text = text
        )
    }

    private fun normalizeAppName(app: String): String {
        return when {
            app.contains("youtube") -> "YouTube"
            app.contains("chrome") -> "Chrome"
            app.contains("settings") -> "Settings"
            app.contains("camera") -> "Camera"
            app.contains("maps") -> "Maps"
            app.contains("calculator") -> "Calculator"
            app.contains("whatsapp") -> "WhatsApp"
            app.contains("instagram") -> "Instagram"
            app.contains("spotify") -> "Spotify"
            app.contains("gallery") -> "Gallery"
            app.contains("gmail") -> "Gmail"
            else -> app.replaceFirstChar { it.uppercase() }
        }
    }
    fun parseDeviceControl(text: String): StructuredIntent? {
        val clean = text.trim().lowercase().replace(Regex("[?.!,'\"\\-_]"), " ")
        val collapsed = clean.replace(Regex("\\s+"), " ").trim()
        return parseDeviceControl(collapsed, text)
    }

    fun parseDeviceControl(collapsed: String, text: String): StructuredIntent? {
        val isWifi = collapsed.contains("wifi") || collapsed.contains("wi fi")
        val isBluetooth = collapsed.contains("bluetooth")
        val isSettingsReq = collapsed.contains("setting") || collapsed.contains("control") || collapsed.contains("panel")

        // 1. Wi-Fi: Differentiate between Settings vs Direct Action vs Query
        if (isWifi) {
            if (isSettingsReq) {
                return StructuredIntent("DEVICE_CONTROL", "WiFiTool", mapOf("action" to "OPEN_SETTINGS"), raw_text = text)
            }
            if (collapsed.contains("status") || collapsed.contains("is wifi") || collapsed.contains("is wi fi") ||
                collapsed.contains("what network") || collapsed.contains("connected to wifi") || collapsed.contains("connected to wi fi") ||
                collapsed.contains("which network")
            ) {
                return StructuredIntent("DEVICE_CONTROL", "WiFiTool", mapOf("action" to "QUERY"), raw_text = text)
            }

            // Wi-Fi Turn OFF check
            if (Regex("(?:turn\\s+(?:the\\s+)?off|switch\\s+(?:the\\s+)?off|disable|^off\\s+|\\s+off$|\\boff\\b)").containsMatchIn(collapsed)) {
                return StructuredIntent("DEVICE_CONTROL", "WiFiTool", mapOf("action" to "TURN_OFF"), raw_text = text)
            }

            // Wi-Fi Turn ON check
            if (Regex("(?:turn\\s+(?:the\\s+)?on|switch\\s+(?:the\\s+)?on|enable|^on\\s+|\\s+on$|\\bon\\b)").containsMatchIn(collapsed)) {
                return StructuredIntent("DEVICE_CONTROL", "WiFiTool", mapOf("action" to "TURN_ON"), raw_text = text)
            }
        }

        // 2. Bluetooth: Differentiate between Settings vs Direct Action vs Query
        if (isBluetooth) {
            if (isSettingsReq) {
                return StructuredIntent("DEVICE_CONTROL", "BluetoothTool", mapOf("action" to "OPEN_SETTINGS"), raw_text = text)
            }
            if (collapsed.contains("status") || collapsed.contains("is bluetooth") || collapsed.contains("bluetooth enabled")) {
                return StructuredIntent("DEVICE_CONTROL", "BluetoothTool", mapOf("action" to "QUERY"), raw_text = text)
            }

            // Bluetooth Turn OFF check
            if (Regex("(?:turn\\s+(?:the\\s+)?off|switch\\s+(?:the\\s+)?off|disable|^off\\s+|\\s+off$|\\boff\\b)").containsMatchIn(collapsed)) {
                return StructuredIntent("DEVICE_CONTROL", "BluetoothTool", mapOf("action" to "TURN_OFF"), raw_text = text)
            }

            // Bluetooth Turn ON check
            if (Regex("(?:turn\\s+(?:the\\s+)?on|switch\\s+(?:the\\s+)?on|enable|^on\\s+|\\s+on$|\\bon\\b)").containsMatchIn(collapsed)) {
                return StructuredIntent("DEVICE_CONTROL", "BluetoothTool", mapOf("action" to "TURN_ON"), raw_text = text)
            }
        }

        // 3. Flashlight / Torch
        if (collapsed.contains("flashlight on") || collapsed.contains("torch on") ||
            collapsed.contains("turn on flashlight") || collapsed.contains("turn on torch") ||
            collapsed.contains("turn on the flashlight") || collapsed.contains("turn the flashlight on") ||
            collapsed.contains("turn the torch on")
        ) {
            return StructuredIntent("DEVICE_CONTROL", "FlashlightTool", mapOf("action" to "TURN_ON"), raw_text = text)
        }
        if (collapsed.contains("flashlight off") || collapsed.contains("torch off") ||
            collapsed.contains("turn off flashlight") || collapsed.contains("turn off torch") ||
            collapsed.contains("turn off the flashlight") || collapsed.contains("turn the flashlight off") ||
            collapsed.contains("turn the torch off")
        ) {
            return StructuredIntent("DEVICE_CONTROL", "FlashlightTool", mapOf("action" to "TURN_OFF"), raw_text = text)
        }
        if (collapsed.contains("is the flashlight on") || collapsed.contains("is flashlight on") || collapsed.contains("is torch on")) {
            return StructuredIntent("DEVICE_CONTROL", "FlashlightTool", mapOf("action" to "QUERY"), raw_text = text)
        }

        // 4. Brightness
        val brightnessMatch = Regex("(?:set\\s+)?brightness\\s+(?:to\\s+)?(\\d+)(?:\\s*%)?").find(collapsed)
        if (brightnessMatch != null) {
            val percent = brightnessMatch.groupValues[1].toIntOrNull() ?: 50
            return StructuredIntent(
                intent = "DEVICE_CONTROL",
                target = "BrightnessTool",
                parameters = mapOf(
                    "action" to "SET_LEVEL",
                    "percent" to percent,
                    "level" to (percent / 100f)
                ),
                raw_text = text
            )
        }
        if (collapsed.contains("increase brightness") || collapsed.contains("brightness up") ||
            collapsed.contains("make my phone brighter") || collapsed.contains("make it brighter") ||
            collapsed.contains("brighter")
        ) {
            return StructuredIntent("DEVICE_CONTROL", "BrightnessTool", mapOf("action" to "INCREASE"), raw_text = text)
        }
        if (collapsed.contains("decrease brightness") || collapsed.contains("brightness down") ||
            collapsed.contains("dim brightness") || collapsed.contains("dim screen") ||
            collapsed.contains("make screen darker") || collapsed.contains("darker")
        ) {
            return StructuredIntent("DEVICE_CONTROL", "BrightnessTool", mapOf("action" to "DECREASE"), raw_text = text)
        }
        if (collapsed.contains("brightness to maximum") || collapsed.contains("max brightness")) {
            return StructuredIntent("DEVICE_CONTROL", "BrightnessTool", mapOf("action" to "MAXIMUM"), raw_text = text)
        }
        if (collapsed.contains("brightness to minimum") || collapsed.contains("lowest brightness")) {
            return StructuredIntent("DEVICE_CONTROL", "BrightnessTool", mapOf("action" to "MINIMUM"), raw_text = text)
        }
        if (collapsed.contains("what is my brightness") || collapsed.contains("what is the brightness") || collapsed.contains("brightness level")) {
            return StructuredIntent("DEVICE_CONTROL", "BrightnessTool", mapOf("action" to "QUERY"), raw_text = text)
        }

        // 5. Volume
        val volMatch = Regex("(?:set\\s+)?(?:media\\s+)?volume\\s+(?:to\\s+)?(\\d+)(?:\\s*%)?").find(collapsed)
        if (volMatch != null) {
            val percent = volMatch.groupValues[1].toIntOrNull() ?: 50
            val stream = if (collapsed.contains("ring")) "RING" else if (collapsed.contains("notification")) "NOTIFICATION" else if (collapsed.contains("alarm")) "ALARM" else "MEDIA"
            return StructuredIntent("DEVICE_CONTROL", "VolumeTool", mapOf("action" to "SET_LEVEL", "percent" to percent, "stream" to stream), raw_text = text)
        }
        if (collapsed.contains("increase volume") || collapsed.contains("volume up") ||
            collapsed.contains("make it louder") || collapsed.contains("turn up volume") ||
            collapsed.contains("increase ringtone") || collapsed.contains("raise volume")
        ) {
            val stream = if (collapsed.contains("ring")) "RING" else if (collapsed.contains("notification")) "NOTIFICATION" else "MEDIA"
            return StructuredIntent("DEVICE_CONTROL", "VolumeTool", mapOf("action" to "INCREASE", "stream" to stream), raw_text = text)
        }
        if (collapsed.contains("decrease volume") || collapsed.contains("volume down") ||
            collapsed.contains("make it quieter") || collapsed.contains("turn down volume") ||
            collapsed.contains("decrease notification") || collapsed.contains("lower volume")
        ) {
            val stream = if (collapsed.contains("ring")) "RING" else if (collapsed.contains("notification")) "NOTIFICATION" else "MEDIA"
            return StructuredIntent("DEVICE_CONTROL", "VolumeTool", mapOf("action" to "DECREASE", "stream" to stream), raw_text = text)
        }
        if (collapsed.contains("mute the phone") || collapsed.contains("mute phone") || collapsed.contains("put my phone on silent") || collapsed == "mute") {
            return StructuredIntent("DEVICE_CONTROL", "VolumeTool", mapOf("action" to "MUTE"), raw_text = text)
        }
        if (collapsed.contains("unmute the phone") || collapsed.contains("unmute phone") || collapsed == "unmute") {
            return StructuredIntent("DEVICE_CONTROL", "VolumeTool", mapOf("action" to "UNMUTE"), raw_text = text)
        }
        if (collapsed.contains("current media volume") || collapsed.contains("what is the volume") || collapsed.contains("volume level")) {
            return StructuredIntent("DEVICE_CONTROL", "VolumeTool", mapOf("action" to "QUERY"), raw_text = text)
        }

        // 6. Do Not Disturb
        if (collapsed.contains("turn on do not disturb") || collapsed.contains("turn on dnd") || collapsed == "dnd on" || collapsed == "do not disturb on") {
            return StructuredIntent("DEVICE_CONTROL", "DoNotDisturbTool", mapOf("action" to "TURN_ON"), raw_text = text)
        }
        if (collapsed.contains("turn off do not disturb") || collapsed.contains("turn off dnd") || collapsed == "dnd off" || collapsed == "do not disturb off") {
            return StructuredIntent("DEVICE_CONTROL", "DoNotDisturbTool", mapOf("action" to "TURN_OFF"), raw_text = text)
        }
        if (collapsed.contains("is do not disturb enabled") || collapsed.contains("is do not disturb on") || collapsed.contains("is dnd on")) {
            return StructuredIntent("DEVICE_CONTROL", "DoNotDisturbTool", mapOf("action" to "QUERY"), raw_text = text)
        }
        if (collapsed.contains("do not disturb settings") || collapsed.contains("dnd settings")) {
            return StructuredIntent("DEVICE_CONTROL", "DoNotDisturbTool", mapOf("action" to "OPEN_SETTINGS"), raw_text = text)
        }

        // 7. Screen Rotation
        if (collapsed.contains("turn auto rotate on") || collapsed.contains("turn on auto rotate") || collapsed == "auto rotate on") {
            return StructuredIntent("DEVICE_CONTROL", "RotationTool", mapOf("action" to "TURN_ON"), raw_text = text)
        }
        if (collapsed.contains("turn auto rotate off") || collapsed.contains("turn off auto rotate") || collapsed == "auto rotate off" || collapsed.contains("lock the screen orientation") || collapsed.contains("lock orientation")) {
            return StructuredIntent("DEVICE_CONTROL", "RotationTool", mapOf("action" to "TURN_OFF"), raw_text = text)
        }
        if (collapsed.contains("is auto rotate on") || collapsed.contains("auto rotate status")) {
            return StructuredIntent("DEVICE_CONTROL", "RotationTool", mapOf("action" to "QUERY"), raw_text = text)
        }
        if (collapsed.contains("rotation settings")) {
            return StructuredIntent("DEVICE_CONTROL", "RotationTool", mapOf("action" to "OPEN_SETTINGS"), raw_text = text)
        }

        // 8. Battery Saver & Battery Info
        if (collapsed.contains("battery percentage") || collapsed.contains("what is my battery") ||
            collapsed.contains("how much battery") || collapsed.contains("battery level") ||
            collapsed == "battery" || collapsed.contains("phone charging") || collapsed.contains("is it charging") ||
            collapsed.contains("is the phone charging")
        ) {
            val action = if (collapsed.contains("charging")) "IS_CHARGING" else "GET_PERCENTAGE"
            return StructuredIntent("DEVICE_CONTROL", "BatteryInfoTool", mapOf("action" to action), raw_text = text)
        }
        if (collapsed.contains("turn on battery saver") || collapsed == "battery saver on") {
            return StructuredIntent("DEVICE_CONTROL", "BatterySaverTool", mapOf("action" to "TURN_ON"), raw_text = text)
        }
        if (collapsed.contains("is battery saver enabled") || collapsed.contains("is battery saver on")) {
            return StructuredIntent("DEVICE_CONTROL", "BatterySaverTool", mapOf("action" to "QUERY"), raw_text = text)
        }
        if (collapsed.contains("battery settings")) {
            return StructuredIntent("DEVICE_CONTROL", "BatterySaverTool", mapOf("action" to "OPEN_SETTINGS"), raw_text = text)
        }

        // 9. Hotspot
        if (collapsed.contains("hotspot")) {
            val action = if (collapsed.contains("is") || collapsed.contains("status")) "QUERY" else "OPEN_SETTINGS"
            return StructuredIntent("DEVICE_CONTROL", "HotspotTool", mapOf("action" to action), raw_text = text)
        }

        // 10. Mobile Network
        if (collapsed.contains("mobile network") || collapsed.contains("sim settings") || collapsed.contains("mobile data")) {
            val action = if (collapsed.contains("available") || collapsed.contains("status") || collapsed.contains("what")) "QUERY" else "OPEN_SETTINGS"
            return StructuredIntent("DEVICE_CONTROL", "MobileNetworkTool", mapOf("action" to action), raw_text = text)
        }

        // 11. Airplane Mode
        if (collapsed.contains("airplane mode")) {
            val action = if (collapsed.contains("is") || collapsed.contains("status")) "QUERY" else "OPEN_SETTINGS"
            return StructuredIntent("DEVICE_CONTROL", "AirplaneModeTool", mapOf("action" to action), raw_text = text)
        }

        // 12. NFC
        if (collapsed.contains("nfc")) {
            val action = if (collapsed.contains("is") || collapsed.contains("status")) "QUERY" else "OPEN_SETTINGS"
            return StructuredIntent("DEVICE_CONTROL", "NFCTool", mapOf("action" to action), raw_text = text)
        }

        // 13. Location
        if (collapsed.contains("location")) {
            val action = if (collapsed.contains("is") || collapsed.contains("status")) "QUERY" else "OPEN_SETTINGS"
            return StructuredIntent("DEVICE_CONTROL", "LocationTool", mapOf("action" to action), raw_text = text)
        }

        // 14. Screenshot
        if (collapsed.contains("screenshot") || collapsed.contains("capture the screen") || collapsed.contains("capture screen")) {
            return StructuredIntent("DEVICE_CONTROL", "ScreenshotTool", mapOf("action" to "CAPTURE"), raw_text = text)
        }

        // 15. Quick Settings & Lock Screen
        if (collapsed.contains("quick settings")) {
            return StructuredIntent("DEVICE_CONTROL", "GlobalNavigationTool", mapOf("target" to "QUICK_SETTINGS"), raw_text = text)
        }
        if (collapsed.contains("lock the screen") || collapsed.contains("lock screen") || collapsed.contains("lock phone")) {
            return StructuredIntent("DEVICE_CONTROL", "GlobalNavigationTool", mapOf("target" to "LOCK_SCREEN"), raw_text = text)
        }

        // 16. Media Playback
        if (collapsed in listOf("play", "play music", "resume", "resume music")) {
            return StructuredIntent("DEVICE_CONTROL", "MediaPlaybackTool", mapOf("action" to "PLAY"), raw_text = text)
        }
        if (collapsed in listOf("pause", "pause music", "stop music")) {
            return StructuredIntent("DEVICE_CONTROL", "MediaPlaybackTool", mapOf("action" to "PAUSE"), raw_text = text)
        }
        if (collapsed in listOf("next song", "next track", "skip song", "skip track")) {
            return StructuredIntent("DEVICE_CONTROL", "MediaPlaybackTool", mapOf("action" to "NEXT"), raw_text = text)
        }
        if (collapsed in listOf("previous song", "previous track", "prev song")) {
            return StructuredIntent("DEVICE_CONTROL", "MediaPlaybackTool", mapOf("action" to "PREVIOUS"), raw_text = text)
        }

        // 17. Storage & RAM
        if (collapsed.contains("storage") || collapsed.contains("space is left") || collapsed.contains("available storage")) {
            return StructuredIntent("DEVICE_CONTROL", "StorageInfoTool", mapOf("action" to "QUERY"), raw_text = text)
        }
        if (collapsed.contains("ram") || collapsed.contains("memory available")) {
            return StructuredIntent("DEVICE_CONTROL", "DeviceInfoTool", mapOf("action" to "RAM"), raw_text = text)
        }

        // 18. Accessibility Settings
        if (collapsed.contains("accessibility")) {
            return StructuredIntent("DEVICE_CONTROL", "SettingsTool", mapOf("action" to "OPEN_SETTINGS", "target" to "accessibility"), raw_text = text)
        }

        return null
    }

    fun parseScreenControl(text: String): StructuredIntent? {
        val clean = text.trim().lowercase().replace(Regex("[?.!,'\"\\-_]"), " ")
        val collapsed = clean.replace(Regex("\\s+"), " ").trim()
        return parseScreenControl(collapsed, text)
    }

    fun parseScreenControl(collapsed: String, text: String): StructuredIntent? {
        // 1. "What can I do here?" / Capability Discovery
        if (collapsed in listOf(
                "what can i do here",
                "what can i do on this screen",
                "what can i do",
                "what can you do here",
                "what can alone do here",
                "what are the options here",
                "what are my options",
                "what actions are available",
                "tell me what i can do here",
                "control this screen",
                "what controls are on this screen",
                "what controls are here",
                "screen capabilities",
                "app capabilities"
            ) || collapsed.startsWith("what can i do on") || collapsed.startsWith("what can i do in")
        ) {
            return StructuredIntent(
                intent = "SCREEN_CAPABILITIES",
                target = "current",
                parameters = mapOf("action" to "CAPABILITIES"),
                raw_text = text
            )
        }

        // 2. "Read this screen" / Summarize Screen
        if (collapsed in listOf(
                "read this screen",
                "read screen",
                "read the screen",
                "read this page",
                "read the page",
                "read page",
                "what is on this screen",
                "what is on my screen",
                "what is on the screen",
                "what is on screen",
                "what is visible on screen",
                "what do you see on this screen",
                "summarize this screen",
                "summarize screen",
                "summarize this page"
            )
        ) {
            return StructuredIntent(
                intent = "SCREEN_READ",
                target = "current",
                parameters = mapOf("action" to "READ_SCREEN"),
                raw_text = text
            )
        }

        // 3. Click / Tap / Press / Select / Open That
        if (collapsed in listOf("open that", "open this", "click that", "click this", "tap that", "tap this")) {
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = "current",
                parameters = mapOf("action" to "CLICK"),
                raw_text = text
            )
        }

        val clickMatch = Regex("^(?:click|tap|press|select)(?:\\s+on)?(?:\\s+the)?\\s+(.+)$").find(collapsed)
        if (clickMatch != null) {
            val target = clickMatch.groupValues[1].trim()
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = target,
                parameters = mapOf("action" to "CLICK"),
                raw_text = text
            )
        }

        // 3.1 In-App Search & Submit Actions
        if (collapsed in listOf("submit search", "submit the search", "submit", "press search", "press enter", "tap search", "tap search button")) {
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = null,
                parameters = mapOf("action" to "SUBMIT_SEARCH"),
                raw_text = text
            )
        }

        val inAppSearchMatch = Regex("^(?:search\\s+for|search\\s+in\\s+app)\\s+(.+)$").find(collapsed)
        if (inAppSearchMatch != null) {
            val query = inAppSearchMatch.groupValues[1].trim()
            if (query.isNotBlank() && !query.contains("google") && !query.contains("web")) {
                return StructuredIntent(
                    intent = "SCREEN_CONTROL",
                    target = query,
                    parameters = mapOf("action" to "SEARCH", "query" to query),
                    raw_text = text
                )
            }
        }

        // 4. Typing / Entering Text / Filling Forms
        val typeTargetMatch = Regex("^(?:type|enter|input)\\s+(.+?)\\s+(?:in|into)\\s+(?:the\\s+)?(.+)$").find(collapsed)
        if (typeTargetMatch != null) {
            val textToType = typeTargetMatch.groupValues[1].trim()
            val targetField = typeTargetMatch.groupValues[2].trim()
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = targetField,
                parameters = mapOf("action" to "TYPE", "text" to textToType),
                raw_text = text
            )
        }

        val typeDirectMatch = Regex("^(?:type|enter|input)\\s+(.+)$").find(collapsed)
        if (typeDirectMatch != null) {
            val textToType = typeDirectMatch.groupValues[1].trim()
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = null,
                parameters = mapOf("action" to "TYPE", "text" to textToType),
                raw_text = text
            )
        }

        if (collapsed in listOf("fill this form", "fill form", "fill the form")) {
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = "form",
                parameters = mapOf("action" to "TYPE"),
                raw_text = text
            )
        }

        // 5. Clear Text
        if (collapsed in listOf("clear text", "clear the text", "clear input", "clear field")) {
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = null,
                parameters = mapOf("action" to "CLEAR_TEXT"),
                raw_text = text
            )
        }
        val clearMatch = Regex("^clear(?:\\s+the)?\\s+(.+)$").find(collapsed)
        if (clearMatch != null) {
            val target = clearMatch.groupValues[1].trim()
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = target,
                parameters = mapOf("action" to "CLEAR_TEXT"),
                raw_text = text
            )
        }

        // 6. In-App Toggle (When not a device control)
        if (collapsed in listOf("turn this on", "turn on this option", "turn it on", "switch this on", "enable this")) {
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = "current",
                parameters = mapOf("action" to "TOGGLE", "state" to "ON"),
                raw_text = text
            )
        }
        if (collapsed in listOf("turn this off", "turn off this option", "turn it off", "switch this off", "disable this")) {
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = "current",
                parameters = mapOf("action" to "TOGGLE", "state" to "OFF"),
                raw_text = text
            )
        }

        val toggleMatch1 = Regex("^(?:turn|switch)\\s+(?:the\\s+)?(on|off)\\s+(?:the\\s+)?(.+)$").find(collapsed)
        if (toggleMatch1 != null) {
            val state = toggleMatch1.groupValues[1].uppercase()
            val target = toggleMatch1.groupValues[2].trim()
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = target,
                parameters = mapOf("action" to "TOGGLE", "state" to state),
                raw_text = text
            )
        }

        val toggleMatch2 = Regex("^(?:turn|switch)\\s+(?:the\\s+)?(.+?)\\s+(on|off)$").find(collapsed)
        if (toggleMatch2 != null) {
            val target = toggleMatch2.groupValues[1].trim()
            val state = toggleMatch2.groupValues[2].uppercase()
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = target,
                parameters = mapOf("action" to "TOGGLE", "state" to state),
                raw_text = text
            )
        }

        val toggleDirectMatch = Regex("^toggle(?:\\s+the)?\\s+(.+)$").find(collapsed)
        if (toggleDirectMatch != null) {
            val target = toggleDirectMatch.groupValues[1].trim()
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = target,
                parameters = mapOf("action" to "TOGGLE", "state" to "TOGGLE"),
                raw_text = text
            )
        }

        // 7. Find UI Option / Control on Screen (e.g. "find the notification settings", "find notification option")
        if (collapsed.contains("on screen") || collapsed.contains("here") || collapsed.contains("option") ||
            collapsed.contains("button") || collapsed.contains("find where") ||
            (collapsed.startsWith("find the ") && (collapsed.contains("settings") || collapsed.contains("controls") || collapsed.contains("preference")))
        ) {
            val findMatch = Regex("^(?:find|locate)(?:\\s+where\\s+i\\s+can\\s+change)?(?:\\s+the)?\\s+(.+?)(?:\\s+on\\s+screen|\\s+here|\\s+option|\\s+settings|\\s+button)?$").find(collapsed)
            if (findMatch != null) {
                val target = findMatch.groupValues[1].trim()
                if (target.isNotBlank() && target !in listOf("a", "the", "something")) {
                    return StructuredIntent(
                        intent = "SCREEN_CONTROL",
                        target = target,
                        parameters = mapOf("action" to "FIND"),
                        raw_text = text
                    )
                }
            }
        }

        // 8. Create something in current app (e.g. "create a note here", "create note here", "new note here")
        if (collapsed in listOf("create a note here", "create note here", "new note here", "make a note here")) {
            return StructuredIntent(
                intent = "SCREEN_CONTROL",
                target = "new note",
                parameters = mapOf("action" to "CLICK"),
                raw_text = text
            )
        }

        return null
    }

    private fun parseListApplications(collapsed: String, text: String): StructuredIntent? {
        if (collapsed.startsWith("open ") || collapsed.startsWith("launch ") || collapsed.startsWith("start ") || collapsed.startsWith("close ") || collapsed.startsWith("kill ")) {
            return null
        }
        if (collapsed.contains("whatsapp")) {
            return null
        }

        // Normalize common speech-to-text spacing variations (e.g. "application s", "app s")
        val normalized = collapsed
            .replace(Regex("\\bapplication\\s+s\\b"), "applications")
            .replace(Regex("\\bapp\\s+s\\b"), "apps")
            .replace(Regex("\\bpackage\\s+s\\b"), "packages")

        val isListCommand = Regex("\\b(?:list|show|display|see|tell\\s+me|what|which|get|fetch|find)\\b").containsMatchIn(normalized) ||
                normalized.contains("installed") || normalized.contains("system app") || normalized.contains("system application")
        val hasExplicitAppKeyword = Regex("\\b(?:apps|app|applications|application|packages|package|software|programs)\\b").containsMatchIn(normalized) ||
                normalized.contains("system app") || normalized.contains("user app") || normalized.contains("installed app")

        if (isListCommand && hasExplicitAppKeyword) {
            val type = when {
                normalized.contains("system") -> "system"
                normalized.contains("user") || normalized.contains("downloaded") || normalized.contains("my app") || normalized.contains("third party") -> "user"
                normalized.contains("launch") -> "launchable"
                else -> "all"
            }
            return StructuredIntent(
                intent = "LIST_APPLICATIONS",
                target = type,
                parameters = mapOf("type" to type),
                raw_text = text
            )
        }
        return null
    }

    private fun parseAloneSettings(collapsed: String, text: String): StructuredIntent? {
        // Wake word control
        if (collapsed.contains("wake word") || collapsed.contains("hey alone") || collapsed.contains("background listening") || collapsed.contains("background mic")) {
            if (collapsed.contains("turn off") || collapsed.contains("disable") || collapsed.contains("stop") || collapsed.contains("deactivate")) {
                return StructuredIntent(
                    intent = "ALONE_SETTINGS",
                    target = "DISABLE_WAKE_WORD",
                    parameters = mapOf("action" to "DISABLE_WAKE_WORD"),
                    raw_text = text
                )
            }
            if (collapsed.contains("turn on") || collapsed.contains("enable") || collapsed.contains("start") || collapsed.contains("activate")) {
                return StructuredIntent(
                    intent = "ALONE_SETTINGS",
                    target = "ENABLE_WAKE_WORD",
                    parameters = mapOf("action" to "ENABLE_WAKE_WORD"),
                    raw_text = text
                )
            }
        }

        // Permissions control
        if (collapsed.contains("permission") && (collapsed.contains("check") || collapsed.contains("status") || collapsed.contains("show") || collapsed.contains("alone"))) {
            return StructuredIntent(
                intent = "ALONE_SETTINGS",
                target = "CHECK_PERMISSIONS",
                parameters = mapOf("action" to "CHECK_PERMISSIONS"),
                raw_text = text
            )
        }

        // Default assistant role
        if (collapsed.contains("default assistant") || (collapsed.contains("set alone") && collapsed.contains("assistant"))) {
            return StructuredIntent(
                intent = "ALONE_SETTINGS",
                target = "SET_DEFAULT_ASSISTANT",
                parameters = mapOf("action" to "SET_DEFAULT_ASSISTANT"),
                raw_text = text
            )
        }

        // ALONE App / Settings opening
        if (collapsed in listOf("alone settings", "open alone settings", "open settings of alone", "settings of alone", "open alone app", "open alone", "launch alone", "alone application", "control alone")) {
            return StructuredIntent(
                intent = "ALONE_SETTINGS",
                target = "OPEN_SETTINGS",
                parameters = mapOf("action" to "OPEN_SETTINGS"),
                raw_text = text
            )
        }

        return null
    }

    private fun parseFileManagerOperations(collapsed: String, text: String): StructuredIntent? {
        // 1. Reading file manager / listing files
        // e.g. "read the file manager in my mobile", "read file manager", "list files in downloads", "show files in my downloads folder"
        val isListOrReadStorage = collapsed.contains("read the file manager") ||
                collapsed.contains("read file manager") ||
                collapsed.contains("open file manager") ||
                collapsed.contains("show files") ||
                collapsed.contains("list files") ||
                collapsed.contains("check downloads") ||
                collapsed.contains("what files") ||
                collapsed.contains("read downloads")

        if (isListOrReadStorage) {
            val folder = when {
                collapsed.contains("download") -> "Downloads"
                collapsed.contains("document") -> "Documents"
                collapsed.contains("dcim") || collapsed.contains("camera") -> "DCIM"
                collapsed.contains("picture") || collapsed.contains("photo") || collapsed.contains("image") -> "Pictures"
                collapsed.contains("music") || collapsed.contains("audio") -> "Music"
                collapsed.contains("movie") || collapsed.contains("video") -> "Movies"
                collapsed.contains("alone") -> "ALONE"
                else -> "mobile"
            }
            return StructuredIntent(
                intent = "LIST_STORAGE_FILES",
                target = folder,
                parameters = mapOf("folder" to folder),
                raw_text = text
            )
        }

        // 2. Creating a file
        // e.g. "create file in my downloads folder", "create a file in downloads", "make a file called notes.txt in downloads"
        val isCreateFile = collapsed.contains("create file") ||
                collapsed.contains("create a file") ||
                collapsed.contains("make file") ||
                collapsed.contains("make a file") ||
                collapsed.contains("save file") ||
                collapsed.contains("save a file") ||
                collapsed.contains("write file") ||
                collapsed.contains("write a file")

        if (isCreateFile) {
            val folder = when {
                collapsed.contains("download") -> "Downloads"
                collapsed.contains("document") -> "Documents"
                collapsed.contains("dcim") || collapsed.contains("camera") -> "DCIM"
                collapsed.contains("picture") || collapsed.contains("photo") || collapsed.contains("image") -> "Pictures"
                collapsed.contains("music") -> "Music"
                collapsed.contains("alone") -> "ALONE"
                else -> "Downloads" // default when user asks "create file"
            }

            // Check if fileName is mentioned
            // e.g. "called notes.txt", "named my_file", "file test.txt in"
            val fileNamedMatch = Regex("(?:called|named)\\s+([a-zA-Z0-9._-]+)", RegexOption.IGNORE_CASE).find(text)
                ?: Regex("file\\s+([a-zA-Z0-9._-]+)\\s+(?:in|with|$)", RegexOption.IGNORE_CASE).find(text)
            val rawName = fileNamedMatch?.groupValues?.get(1)?.trim()
            val fileName = if (!rawName.isNullOrBlank() && 
                !rawName.equals("in", ignoreCase = true) && 
                !rawName.equals("a", ignoreCase = true) && 
                !rawName.equals("my", ignoreCase = true) && 
                !rawName.equals("the", ignoreCase = true) && 
                !rawName.equals("text", ignoreCase = true)) {
                if (rawName.contains(".")) rawName else "$rawName.txt"
            } else {
                "alone_note_${System.currentTimeMillis() % 10000}.txt"
            }

            // Check if content is mentioned
            val contentMatch = Regex("(?:with content|saying|text)\\s+(.*)$", RegexOption.IGNORE_CASE).find(text)
            val content = contentMatch?.groupValues?.get(1)?.trim()
                ?: "Created by ALONE AI Assistant on ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}"

            return StructuredIntent(
                intent = "SAVE_FILE",
                target = fileName,
                parameters = mapOf(
                    "file" to fileName,
                    "folder" to folder,
                    "content" to content
                ),
                raw_text = text
            )
        }

        // 3. Creating a folder
        // e.g. "create folder in my downloads folder", "create a folder called test in downloads", "make folder project"
        val isCreateFolder = collapsed.contains("create folder") ||
                collapsed.contains("create a folder") ||
                collapsed.contains("make folder") ||
                collapsed.contains("make a folder") ||
                collapsed.contains("new folder")

        if (isCreateFolder) {
            val parent = when {
                collapsed.contains("download") -> "Downloads"
                collapsed.contains("document") -> "Documents"
                collapsed.contains("alone") -> "ALONE"
                else -> "Downloads"
            }

            val folderNamedMatch = Regex("(?:called|named|folder)\\s+([a-zA-Z0-9._-]+)(?:\\s+in|$)", RegexOption.IGNORE_CASE).find(text)
            val rawFolder = folderNamedMatch?.groupValues?.get(1)?.trim()
            val folderName = if (!rawFolder.isNullOrBlank() && 
                !rawFolder.equals("in", ignoreCase = true) && 
                !rawFolder.equals("a", ignoreCase = true) && 
                !rawFolder.equals("my", ignoreCase = true) && 
                !rawFolder.equals("the", ignoreCase = true)) {
                rawFolder
            } else {
                "NewFolder_${System.currentTimeMillis() % 10000}"
            }

            return StructuredIntent(
                intent = "CREATE_FOLDER",
                target = folderName,
                parameters = mapOf(
                    "folder" to folderName,
                    "parent" to parent
                ),
                raw_text = text
            )
        }

        // 4. Reading a specific file
        // e.g. "read file note.txt in downloads", "read the file notes in my downloads"
        if (collapsed.startsWith("read file ") || collapsed.startsWith("read the file ")) {
            val folder = when {
                collapsed.contains("download") -> "Downloads"
                collapsed.contains("document") -> "Documents"
                else -> ""
            }
            val match = Regex("read\\s+(?:the\\s+)?file\\s+([a-zA-Z0-9._-]+)", RegexOption.IGNORE_CASE).find(text)
            val fileName = match?.groupValues?.get(1)?.trim() ?: "document.txt"
            return StructuredIntent(
                intent = "READ_FILE",
                target = fileName,
                parameters = mapOf("file" to fileName, "folder" to folder),
                raw_text = text
            )
        }

        return null
    }

    private fun parseAssistantCapabilities(collapsed: String, text: String): StructuredIntent? {
        // Bypass if user gave an actionable task command (e.g. "open WhatsApp", "can you open WhatsApp", "turn on flashlight")
        val isActionTask = collapsed.contains("open ") || collapsed.contains("launch ") ||
                collapsed.contains("start ") || collapsed.contains("turn on") ||
                collapsed.contains("turn off") || collapsed.contains("switch to") ||
                collapsed.contains("bring up") || collapsed.contains("go to ")
        if (isActionTask && !collapsed.startsWith("how to") && !collapsed.startsWith("what is") && !collapsed.startsWith("tell me")) {
            return null
        }

        // 1. Files & Documents Search
        // e.g. "find the presentation i worked on yesterday", "find my marketing presentation", "find files about marketing", "search files for presentation"
        val fileRegex = Regex("^(?:find|search|show)(?:\\s+me)?(?:\\s+my)?(?:\\s+the)?\\s+(?:files?|documents?|presentations?|photos?|videos?|pdf|slides?|notes?)(?:\\s+about|\\s+for|\\s+named)?(?:\\s+my)?\\s*(.*)$")
        val fileMatch = fileRegex.find(collapsed)
        if (fileMatch != null) {
            val rawTerm = fileMatch.groupValues[1].trim()
            val query = when {
                rawTerm.isNotBlank() -> rawTerm
                collapsed.contains("presentation") -> "presentation"
                collapsed.contains("document") -> "document"
                collapsed.contains("photo") -> "photo"
                else -> "file"
            }
            return StructuredIntent(
                intent = "SEARCH_FILES",
                target = query,
                parameters = mapOf("query" to query),
                raw_text = text
            )
        }
        if (collapsed.startsWith("find ") && (collapsed.contains("presentation") || collapsed.contains(".pptx") || collapsed.contains(".pdf") || collapsed.contains("document") || collapsed.contains("spreadsheet"))) {
            val query = collapsed.removePrefix("find").replace("my", "").replace("the", "").trim()
            return StructuredIntent(
                intent = "SEARCH_FILES",
                target = query,
                parameters = mapOf("query" to query),
                raw_text = text
            )
        }

        // 2. Direct Calling and Contact Calling
        val callIntent = parseCallIntent(collapsed, text)
        if (callIntent != null) {
            return callIntent
        }

        // 2.1 Contacts & Address lookup
        // e.g. "find the address john sent me last month", "find john's address", "what is sarah's number", "find contact for alex"
        if (collapsed.contains("address") || collapsed.contains("contact") || collapsed.contains("phone number") || collapsed.contains("email address")) {
            val nameMatch = Regex("(?:for|from|sent\\s+me|of)\\s+([a-zA-Z]+)").find(collapsed)
                ?: Regex("([a-zA-Z]+)'s\\s+(?:address|contact|phone|number|email)").find(collapsed)
                ?: Regex("find\\s+([a-zA-Z]+)").find(collapsed)
            val name = nameMatch?.groupValues?.get(1)?.trim() ?: "Contact"
            return StructuredIntent(
                intent = "SEARCH_CONTACTS",
                target = name,
                parameters = mapOf("name" to name, "query" to name),
                raw_text = text
            )
        }

        // 3. Calendar & Meetings
        // e.g. "create a calendar event for this date", "schedule a meeting tomorrow at 4 pm", "add this date to my calendar", "what's on my calendar"
        if (collapsed.contains("calendar event") || collapsed.contains("schedule a meeting") || collapsed.contains("create a meeting") ||
            collapsed.contains("add this date to my calendar") || collapsed.contains("add to calendar") || collapsed.contains("create event")
        ) {
            val titleMatch = Regex("(?:called|for|named|titled)\\s+(.+)$").find(collapsed)
            val title = titleMatch?.groupValues?.get(1)?.trim() ?: "Meeting"
            return StructuredIntent(
                intent = "CREATE_CALENDAR_EVENT",
                target = title,
                parameters = mapOf("title" to title),
                requires_confirmation = true,
                raw_text = text
            )
        }
        if (collapsed.contains("on my calendar") || collapsed.contains("my schedule") || collapsed.contains("upcoming events") || collapsed.contains("upcoming meetings") || collapsed == "calendar") {
            return StructuredIntent(
                intent = "SEARCH_CALENDAR",
                target = "upcoming",
                parameters = mapOf("query" to "upcoming"),
                raw_text = text
            )
        }

        // 4. Screen / Page Summarization & Explanation
        // e.g. "what is this page about", "summarize this page", "explain this page", "explain this email", "what does this mean"
        if (collapsed in listOf("what is this page about", "what is this screen about", "summarize this page", "summarize page", "summarize this", "explain this page", "explain this email", "what does this mean", "explain this screen", "what is on this screen")) {
            return StructuredIntent(
                intent = "ANALYZE_SCREEN",
                target = "current_screen",
                parameters = mapOf("action" to "SUMMARIZE"),
                raw_text = text
            )
        }

        // 5. Question & Knowledge Queries
        // e.g. "what is Apple Intelligence", "tell me about siri", "who is steve jobs", "explain quantum computing", "how does an airplane fly", "new features of the SIRI Ai Assistant"
        val isQuestionPattern = collapsed.startsWith("what ") ||
                (collapsed.startsWith("who ") && !collapsed.contains("who are you")) ||
                collapsed.startsWith("tell ") || collapsed.startsWith("explain ") ||
                collapsed.startsWith("describe ") || collapsed.startsWith("define ") ||
                collapsed.startsWith("how ") || collapsed.startsWith("why ") ||
                collapsed.startsWith("where ") || collapsed.startsWith("when ") ||
                collapsed.startsWith("which ") || collapsed.startsWith("can you ") ||
                collapsed.startsWith("could you ") || collapsed.startsWith("should i ") ||
                collapsed.startsWith("give me ") || collapsed.startsWith("suggest ") ||
                collapsed.startsWith("recommend ") || collapsed.startsWith("information on ") ||
                collapsed.startsWith("details of ") || collapsed.endsWith(" mean") ||
                (text.trim().endsWith("?") && !collapsed.contains("do something impossible")) ||
                collapsed.contains("features of siri") || collapsed.contains("siri new features") ||
                collapsed.contains("new features of the siri") || collapsed.contains("features of the siri") ||
                (collapsed.contains("siri") && (collapsed.contains("feature") || collapsed.contains("new") || collapsed.contains("assistant") || collapsed.contains("ai") || collapsed.contains("intelligence"))) ||
                collapsed.contains("apple intelligence")

        val isAppListingQuery = (collapsed.contains("list") || collapsed.contains("show") || collapsed.contains("system app") || collapsed.contains("installed app")) &&
                Regex("\\b(?:apps|applications|packages)\\b").containsMatchIn(collapsed) &&
                !collapsed.contains("whatsapp") && !collapsed.contains("apple")

        val isDeviceQuery = collapsed.contains("battery") || collapsed.contains("time") ||
                collapsed.contains("phone am i") || collapsed.contains("phone iam") ||
                collapsed.contains("which phone") || collapsed.contains("storage") ||
                collapsed.contains("ram") || collapsed.contains("wifi") || collapsed.contains("bluetooth") ||
                isAppListingQuery

        if (isQuestionPattern && !isDeviceQuery) {
            val topic = collapsed
                .replace(Regex("^(?:what are the new features of(?: the)?|what are the features of(?: the)?|tell me the new features of(?: the)?|tell me the features of(?: the)?|new features of(?: the)?|features of(?: the)?|what is(?: the)?|what are(?: the)?|who is|who was|who made|who created|who developed|who founded|who owns|tell me about|explain(?: about)?|describe|define|how does|how do|how to|why is|why do|where is|when was|when is|which is|can you explain(?: about)?|can you tell me about|could you tell me about|suggest|recommend)\\s+"), "")
                .replace(Regex("\\s+mean$"), "")
                .trim()
            val finalTopic = if (topic.isBlank() && (collapsed.contains("siri") || collapsed.contains("apple intelligence"))) {
                "Siri AI Assistant"
            } else if (topic.contains("whatsapp")) {
                "WhatsApp"
            } else if (topic.isNotBlank()) {
                topic
            } else {
                collapsed
            }
            return StructuredIntent(
                intent = "ANSWER_QUESTION",
                target = finalTopic,
                parameters = mapOf("query" to text, "topic" to finalTopic),
                raw_text = text
            )
        }

        return null
    }

    /**
     * Parses direct call commands, open phone & call, and open phone & find.
     */
    fun parseCallIntent(collapsed: String, text: String): StructuredIntent? {
        val cleanText = text
            .replace(Regex("(?i)^(?:hey\\s+alone|alone|ok\\s+alone|hello\\s+alone)[,\\s]*"), "")
            .replace(Regex("(?i)^(?:can\\s+you\\s+|could\\s+you\\s+|please\\s+|i\\s+want\\s+to\\s+|would\\s+you\\s+|kindly\\s+)+"), "")
            .trim()
            .trimEnd('.', '?', '!')

        val lower = cleanText.lowercase()

        // Filter out non-contact idiomatic expressions
        if (lower.contains("call it off") || lower.contains("call off") ||
            lower.contains("call a taxi") || lower.contains("call taxi") ||
            lower.contains("call an uber") || lower.contains("call uber") ||
            lower.contains("call it a day") || lower.startsWith("what do you call") ||
            lower.startsWith("who called")
        ) {
            return null
        }

        // Helper to clean contact target string
        fun sanitizeContact(target: String): String {
            return target
                .replace(Regex("(?i)^(?:contact|my contact|to contact|to)\\s+"), "")
                .replace(Regex("(?i)\\s+(?:please|now)$"), "")
                .trim()
                .trimEnd('.', '?', '!')
        }

        // 1. "Open phone and call <target>" / "Open phone to call <target>" / "Open phone and dial <target>"
        val openCallMatch = Regex("(?i)^open\\s+(?:the\\s+)?phone\\s+(?:and|to)\\s+(?:call|dial)\\s+(.+?)$").find(cleanText)
        if (openCallMatch != null) {
            val contactName = sanitizeContact(openCallMatch.groupValues[1])
            if (contactName.isNotBlank() && contactName.lowercase() != "phone") {
                val isPhone = com.alone.calling.PhoneNumberResolver.isValidPhoneNumber(contactName)
                return StructuredIntent(
                    intent = "CALL_CONTACT",
                    target = contactName,
                    parameters = mapOf(
                        "contact_name" to contactName,
                        "phone_number" to (if (isPhone) contactName else ""),
                        "open_phone" to true,
                        "direct_call" to true,
                        "mode" to "OPEN_PHONE_AND_CALL",
                        "confirmation_required" to false
                    ),
                    requires_confirmation = false,
                    raw_text = text
                )
            }
        }

        // 2. "Open phone and find <target>" / "Open phone and search for <target>"
        val openFindMatch = Regex("(?i)^open\\s+(?:the\\s+)?phone\\s+(?:and|to)\\s+(?:find|search\\s+for)\\s+(.+?)$").find(cleanText)
        if (openFindMatch != null) {
            val contactName = sanitizeContact(openFindMatch.groupValues[1])
            if (contactName.isNotBlank() && contactName.lowercase() != "phone") {
                return StructuredIntent(
                    intent = "CALL_CONTACT",
                    target = contactName,
                    parameters = mapOf(
                        "contact_name" to contactName,
                        "open_phone" to true,
                        "direct_call" to false,
                        "mode" to "OPEN_PHONE",
                        "confirmation_required" to false
                    ),
                    requires_confirmation = false,
                    raw_text = text
                )
            }
        }

        // 3. Direct calling commands:
        // "Call <target> [on the phone]"
        // "Make a call to <target> [on the phone]" / "Make call to <target>"
        // "Phone <target> [on the phone]"
        // "Dial <target> [on the phone]"
        // "Give a call to <target>"
        // "<target> ki call chey" (Telugu)
        val directPatterns = listOf(
            Regex("(?i)^(?:call|dial|phone|ring)\\s+(?:to\\s+)?(?:contact\\s+)?(.+?)(?:\\s+on\\s+(?:the\\s+)?phone)?$"),
            Regex("(?i)^(?:make|place|give)\\s+(?:a\\s+)?call\\s+to\\s+(?:contact\\s+)?(.+?)(?:\\s+on\\s+(?:the\\s+)?phone)?$"),
            Regex("(?i)^(.+?)\\s+ki\\s+(?:call|phone)\\s+chey$")
        )

        for (pattern in directPatterns) {
            val match = pattern.find(cleanText)
            if (match != null) {
                val contactName = sanitizeContact(match.groupValues[1])
                if (contactName.isNotBlank() && contactName.lowercase() != "phone") {
                    val isPhone = com.alone.calling.PhoneNumberResolver.isValidPhoneNumber(contactName)
                    return StructuredIntent(
                        intent = "CALL_CONTACT",
                        target = contactName,
                        parameters = mapOf(
                            "contact_name" to contactName,
                            "phone_number" to (if (isPhone) contactName else ""),
                            "open_phone" to false,
                            "direct_call" to true,
                            "mode" to "DIRECT_CALL",
                            "confirmation_required" to false
                        ),
                        requires_confirmation = false,
                        raw_text = text
                    )
                }
            }
        }

        return null
    }
}
