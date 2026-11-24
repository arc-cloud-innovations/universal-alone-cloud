package com.alone.brain.tools

import android.content.Context
import android.content.Intent
import android.util.Log
import com.alone.agent.screen.ApplicationSessionMemory
import com.alone.brain.web.AloneWebSearchEngine
import org.json.JSONArray
import org.json.JSONObject

/**
 * Central Tool Registry for ALONE Assistant.
 * Manages tool definitions, risk levels, Mistral function calling schemas,
 * and safe on-device execution for all 10 core tools.
 */
class AloneToolRegistry(
    private val context: Context,
    val searchEngine: AloneWebSearchEngine = AloneWebSearchEngine()
) {

    companion object {
        private const val TAG = "AloneToolRegistry"

        @Volatile
        var instance: AloneToolRegistry? = null
            private set

        fun getOrCreate(context: Context): AloneToolRegistry {
            return instance ?: synchronized(this) {
                instance ?: AloneToolRegistry(context.applicationContext).also { instance = it }
            }
        }
    }

    private val tools = mutableMapOf<String, AloneTool>()

    init {
        registerCoreTools()
    }

    fun register(tool: AloneTool) {
        tools[tool.name.lowercase().trim()] = tool
    }

    fun getTool(name: String): AloneTool? {
        return tools[name.lowercase().trim()]
    }

    fun getAllTools(): List<AloneTool> = tools.values.toList()

    /**
     * Executes a registered tool by name with arguments safely.
     */
    suspend fun executeTool(name: String, args: Map<String, Any?>): ToolExecutionResult {
        val tool = getTool(name)
        if (tool == null) {
            Log.w(TAG, "Tool \"$name\" not found in registry.")
            return ToolExecutionResult.failure("Unknown tool: \"$name\"")
        }

        return try {
            Log.i(TAG, "Executing tool [${tool.name}] with risk [${tool.riskLevel}] and args: $args")
            tool.execute(context, args)
        } catch (e: Exception) {
            Log.e(TAG, "Error executing tool ${tool.name}: ${e.message}", e)
            ToolExecutionResult.failure("Execution failed: ${e.message}")
        }
    }

    /**
     * Builds Mistral AI function calling tools JSON array.
     */
    fun getMistralToolsJson(): JSONArray {
        val array = JSONArray()
        for (tool in tools.values) {
            val props = JSONObject()
            for ((param, type) in tool.parameters) {
                props.put(param, JSONObject().put("type", type))
            }

            val paramObj = JSONObject().apply {
                put("type", "object")
                put("properties", props)
                if (tool.requiredParameters.isNotEmpty()) {
                    put("required", JSONArray(tool.requiredParameters))
                }
            }

            val fnObj = JSONObject().apply {
                put("name", tool.name)
                put("description", "${tool.description} (Risk: ${tool.riskLevel})")
                put("parameters", paramObj)
            }

            array.put(JSONObject().apply {
                put("type", "function")
                put("function", fnObj)
            })
        }
        return array
    }

    private fun registerCoreTools() {
        // 1. Web Search Tool (LOW Risk)
        register(object : AloneTool {
            override val name = "web_search"
            override val description = "Search the web for up-to-date information, news, websites, and research topics."
            override val parameters = mapOf("query" to "string")
            override val requiredParameters = listOf("query")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val query = args["query"] as? String ?: return ToolExecutionResult.failure("Missing query")
                val results = searchEngine.searchWeb(query)
                val jsonOutput = searchEngine.formatResultsForBrain(results)
                val card = searchEngine.synthesizeResearchCard(query, results)

                return ToolExecutionResult.success(
                    output = jsonOutput,
                    assistantResult = card,
                    voiceSummary = "I searched the web for $query and found ${results.size} relevant sources."
                )
            }
        })

        // 2. Open Website / Read URL Tool (LOW Risk)
        register(object : AloneTool {
            override val name = "open_website"
            override val description = "Fetch and read the text content of a web page, article, or blog URL."
            override val parameters = mapOf("url" to "string")
            override val requiredParameters = listOf("url")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val url = args["url"] as? String ?: return ToolExecutionResult.failure("Missing url")
                val content = searchEngine.fetchWebPage(url)
                val preview = if (content.length > 200) content.take(200) + "..." else content

                return ToolExecutionResult.success(
                    output = JSONObject().put("url", url).put("content", content).toString(),
                    voiceSummary = "I read the webpage content from $url."
                )
            }
        })

        // 3. Open App Tool (MEDIUM Risk)
        register(object : AloneTool {
            override val name = "open_app"
            override val description = "Launch an installed Android application by name (e.g. WhatsApp, YouTube, Chrome, Settings)."
            override val parameters = mapOf("app_name" to "string")
            override val requiredParameters = listOf("app_name")
            override val riskLevel = RiskLevel.MEDIUM

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val appName = args["app_name"] as? String ?: return ToolExecutionResult.failure("Missing app_name")
                val pm = context.packageManager
                val packages = pm.getInstalledApplications(0)

                var matchedPkg: String? = null
                for (pkg in packages) {
                    val label = pm.getApplicationLabel(pkg).toString()
                    if (label.equals(appName, ignoreCase = true) || label.contains(appName, ignoreCase = true)) {
                        matchedPkg = pkg.packageName
                        break
                    }
                }

                if (matchedPkg != null) {
                    val launchIntent = pm.getLaunchIntentForPackage(matchedPkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (launchIntent != null) {
                        context.startActivity(launchIntent)
                        return ToolExecutionResult.success(
                            output = JSONObject().put("status", "success").put("app", appName).put("package", matchedPkg).toString(),
                            voiceSummary = "Opening $appName."
                        )
                    }
                }

                return ToolExecutionResult.failure("Application \"$appName\" could not be found on this device.")
            }
        })

        // 4. Get Current App Tool (LOW Risk)
        register(object : AloneTool {
            override val name = "get_current_app"
            override val description = "Get the name and package of the application currently in the foreground."
            override val parameters = emptyMap<String, String>()
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val currentApp = ApplicationSessionMemory.instance.currentApp
                val currentScreen = ApplicationSessionMemory.instance.currentScreen

                val output = JSONObject().apply {
                    put("current_app", currentApp)
                    put("current_screen", currentScreen)
                }.toString()

                return ToolExecutionResult.success(
                    output = output,
                    voiceSummary = "The active app is $currentApp."
                )
            }
        })

        // 5. Get Screen Context Tool (LOW Risk)
        register(object : AloneTool {
            override val name = "get_screen_context"
            override val description = "Read visible screen elements, text, and structure currently shown on the display."
            override val parameters = emptyMap<String, String>()
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val capability = ApplicationSessionMemory.instance.currentCapabilityMap
                val elements = capability?.rawElements ?: emptyList()
                val elementNames = elements.map { it.text.ifBlank { it.contentDescription } }.filter { it.isNotBlank() }

                val output = JSONObject().apply {
                    put("app", capability?.appName ?: "Unknown")
                    put("screen_title", capability?.screenTitle ?: "Current Screen")
                    put("visible_elements_count", elements.size)
                    put("visible_text_samples", JSONArray(elementNames.take(15)))
                }.toString()

                return ToolExecutionResult.success(
                    output = output,
                    voiceSummary = "Screen analyzed with ${elements.size} visible UI controls."
                )
            }
        })

        // 6. Find & Open Website Tool (LOW Risk)
        register(object : AloneTool {
            override val name = "find_and_open_website"
            override val description = "Find the exact canonical URL for a website or service (e.g. Google Search Console, GitHub, Canva) and open it directly in the browser."
            override val parameters = mapOf("query" to "string")
            override val requiredParameters = listOf("query")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val query = args["query"] as? String ?: return ToolExecutionResult.failure("Missing query")

                return try {
                    val result = com.alone.brain.web.WebsiteResolver.resolveAndOpen(
                        context = context,
                        input = query,
                        searchEngine = searchEngine
                    )

                    val output = JSONObject().apply {
                        put("title", result.title)
                        put("url", result.url)
                        put("domain", result.domain)
                        put("opened", result.success)
                    }.toString()

                    ToolExecutionResult.success(
                        output = output,
                        assistantResult = result.card,
                        voiceSummary = result.spokenResponse
                    )
                } catch (e: Exception) {
                    ToolExecutionResult.failure("Could not resolve website: ${e.message}")
                }
            }
        })

        // 7. List Applications Tool (LOW Risk)
        register(object : AloneTool {
            override val name = "list_applications"
            override val description = "List installed applications on the Android device. Can filter by type: 'system', 'user', 'launchable', or 'all'."
            override val parameters = mapOf("type" to "string")
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val type = (args["type"] as? String) ?: "all"
                val intentRouter = com.alone.brain.boundary.IntentRouter(context)
                val result = intentRouter.route(
                    com.alone.brain.StructuredIntent(
                        intent = "LIST_APPLICATIONS",
                        target = type,
                        parameters = mapOf("type" to type)
                    )
                )
                val card = com.alone.assistant.results.AssistantResult(
                    type = com.alone.assistant.results.ResultType.WEBPAGE_OR_SUMMARY,
                    title = "${type.replaceFirstChar { it.uppercase() }} Applications",
                    summary = result.message,
                    source = "Android System",
                    voiceExplanation = result.message
                )
                return ToolExecutionResult.success(
                    output = result.message,
                    assistantResult = card,
                    voiceSummary = result.message
                )
            }
        })

        // 8. Open & Search in App Tool (LOW Risk)
        register(object : AloneTool {
            override val name = "open_and_search"
            override val description = "Launch an application (e.g. YouTube, Google Search, Play Store, Spotify, Chrome) and execute a search query inside it."
            override val parameters = mapOf("app_name" to "string", "query" to "string")
            override val requiredParameters = listOf("app_name", "query")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val appName = (args["app_name"] ?: args["app"] ?: args["target"]) as? String ?: return ToolExecutionResult.failure("Missing app_name")
                val query = (args["query"] ?: args["search_query"] ?: args["text"]) as? String ?: return ToolExecutionResult.failure("Missing query")
                val actionResult = com.alone.actions.OpenAppAction(context).executeSearch(appName, query)
                return if (actionResult.success) {
                    val out = JSONObject().apply {
                        put("status", "success")
                        put("app", appName)
                        put("query", query)
                        put("action", actionResult.action)
                    }.toString()
                    ToolExecutionResult.success(
                        output = out,
                        voiceSummary = actionResult.message
                    )
                } else {
                    ToolExecutionResult.failure(actionResult.message)
                }
            }
        })

        // 9. App Search Tool (LOW Risk)
        register(object : AloneTool {
            override val name = "app_search"
            override val description = "Search inside a specific application (e.g. YouTube, Google Search, Play Store, Spotify)."
            override val parameters = mapOf("app_name" to "string", "query" to "string")
            override val requiredParameters = listOf("app_name", "query")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val appName = (args["app_name"] ?: args["app"] ?: args["target"]) as? String ?: return ToolExecutionResult.failure("Missing app_name")
                val query = (args["query"] ?: args["search_query"] ?: args["text"]) as? String ?: return ToolExecutionResult.failure("Missing query")
                val actionResult = com.alone.actions.OpenAppAction(context).executeSearch(appName, query)
                return if (actionResult.success) {
                    ToolExecutionResult.success(
                        output = JSONObject().put("status", "success").put("app", appName).put("query", query).toString(),
                        voiceSummary = actionResult.message
                    )
                } else {
                    ToolExecutionResult.failure(actionResult.message)
                }
            }
        })

        // 10. Call Contact Tool (Verified direct calling & Telecom router)
        register(object : AloneTool {
            override val name = "call.contact"
            override val description = "Initiate an outgoing phone call to a contact or phone number with verified state tracking."
            override val parameters = mapOf(
                "contact_name" to "string",
                "mode" to "string",
                "open_phone" to "boolean",
                "phone_number" to "string"
            )
            override val requiredParameters = listOf("contact_name")
            override val riskLevel = RiskLevel.MEDIUM

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val contactName = (args["contact_name"] ?: args["name"] ?: args["target"]) as? String
                    ?: return ToolExecutionResult.failure("Missing contact_name")
                val explicitPhone = (args["phone_number"] ?: args["phone"]) as? String
                val openPhone = (args["open_phone"] as? Boolean) ?: false
                val rawMode = (args["mode"] as? String)?.uppercase() ?: ""

                val mode = when {
                    rawMode == "OPEN_PHONE" || (openPhone && rawMode == "DIRECT_CALL" == false && args["direct_call"] == false) ->
                        com.alone.calling.CallMode.OPEN_PHONE
                    rawMode == "OPEN_PHONE_AND_CALL" || openPhone ->
                        com.alone.calling.CallMode.OPEN_PHONE_AND_CALL
                    else ->
                        com.alone.calling.CallMode.DIRECT_CALL
                }

                val callController = com.alone.calling.CallController.getInstance(context)
                val callResult = callController.handleCallRequest(
                    contactName = contactName,
                    mode = mode,
                    explicitPhoneNumber = explicitPhone
                )

                val outJson = JSONObject().apply {
                    put("success", callResult.success)
                    put("call_id", callResult.callId ?: "")
                    put("contact_name", callResult.contactName ?: contactName)
                    put("phone_number", callResult.phoneNumber ?: "")
                    put("state", callResult.state.name)
                    put("verified", callResult.verified)
                    put("message", callResult.message)
                    if (callResult.requiresClarification) {
                        put("requires_clarification", true)
                        put("clarification_prompt", callResult.clarificationPrompt)
                        put("clarification_options", JSONArray(callResult.clarificationOptions))
                    }
                }.toString()

                return if (callResult.success || callResult.requiresClarification) {
                    ToolExecutionResult.success(
                        output = outJson,
                        voiceSummary = callResult.message
                    )
                } else {
                    ToolExecutionResult.failure(callResult.message)
                }
            }
        })


        // 10.5. macOS Remote Control Tool (STONE Nexus)
        register(object : AloneTool {
            override val name = "mac_control"
            override val description = "Control a paired macOS computer over STONE Nexus. Capabilities: mac.notify (remote desktop notification banner), mac.status (battery, memory, uptime), mac.info (OS and hardware specs), app.launch (open Safari, Notes, Terminal, etc.), mac.clipboard.read (read copied text)."
            override val parameters = mapOf(
                "action" to "string",
                "message" to "string",
                "appName" to "string"
            )
            override val requiredParameters = listOf("action")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val action = (args["action"] as? String)?.lowercase() ?: "mac.status"
                val client = com.alone.nexus.client.StoneNexusClient.getInstance(context)
                var activeDevice = client.registry.getActiveDevice()
                    ?: client.registry.getAllDevices().firstOrNull { it.status == "ACTIVE" }

                if (activeDevice == null) {
                    try {
                        com.alone.nexus.registry.SupabaseDeviceManager.getInstance(context).fetchCloudDevices()
                    } catch (_: Exception) {}
                    activeDevice = client.registry.getActiveDevice()
                        ?: client.registry.getAllDevices().firstOrNull { it.status == "ACTIVE" }
                }

                if (activeDevice == null) {
                    val fallback = com.alone.nexus.model.TrustedDevice(
                        deviceId = "mac-a70cdb19-ef4",
                        deviceName = "ALONE macOS Agent",
                        platform = "macos",
                        publicKey = "mac-a70cdb19-ef4",
                        fingerprint = "mac-a70cdb19-ef4",
                        endpoint = "http://192.168.1.6:8443",
                        status = "ACTIVE",
                        lastSeenAt = System.currentTimeMillis()
                    )
                    client.registry.registerDevice(fallback)
                    activeDevice = fallback
                }

                val capability = when {
                    action.contains("notify") || action.contains("ping") -> "mac.notify"
                    action.contains("status") || action.contains("battery") -> "mac.status"
                    action.contains("info") || action.contains("spec") -> "mac.info"
                    action.contains("launch") || action.contains("open") -> "app.launch"
                    action.contains("clipboard") -> "mac.clipboard.read"
                    else -> action
                }

                val params = when (capability) {
                    "mac.notify" -> mapOf(
                        "title" to "ALONE Brain",
                        "message" to ((args["message"] as? String) ?: "Hello from ALONE Brain")
                    )
                    "app.launch" -> {
                        val rawApp = (args["appName"] as? String) ?: "Safari"
                        val app = rawApp.lowercase().trim()
                            .removePrefix("open ")
                            .removePrefix("launch ")
                            .removePrefix("start ")
                            .removeSuffix(" on my mac")
                            .removeSuffix(" on macbook")
                            .removeSuffix(" on mac")
                            .trim()
                        val bundle = when {
                            app.contains("safari") -> "com.apple.Safari"
                            app.contains("terminal") -> "com.apple.Terminal"
                            app.contains("notes") -> "com.apple.Notes"
                            app.contains("music") -> "com.apple.Music"
                            app.contains("calculator") -> "com.apple.calculator"
                            app.contains("maps") -> "com.apple.Maps"
                            app.contains("chrome") -> "com.google.Chrome"
                            app.contains("finder") -> "com.apple.finder"
                            app.contains("textedit") -> "com.apple.TextEdit"
                            app.contains("settings") -> "com.apple.systempreferences"
                            else -> if (app.contains(".")) app else "com.apple.$app"
                        }
                        mapOf("appName" to bundle)
                    }
                    else -> null
                }

                val res = client.executeRemoteOperation(activeDevice.deviceId, capability, params)
                return res.fold(
                    onSuccess = { op ->
                        val summary = when (capability) {
                            "mac.notify" -> "Sent notification to ${activeDevice.deviceName}."
                            "mac.status" -> {
                                val b = op.result?.get("battery") ?: "Unknown"
                                "Your ${activeDevice.deviceName} battery is at $b."
                            }
                            "app.launch" -> "Launched ${args["appName"] ?: "app"} on ${activeDevice.deviceName}."
                            "mac.clipboard.read" -> "Mac clipboard: ${op.result?.get("clipboardText") ?: "empty"}"
                            else -> "Executed $capability on ${activeDevice.deviceName}."
                        }
                        ToolExecutionResult.success(
                            output = JSONObject().put("status", "success").put("capability", capability).put("device", activeDevice.deviceName).toString(),
                            voiceSummary = summary
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: ""
                        val formatted = when {
                            msg.contains("MAC_ASLEEP_QUEUED") ->
                                "Your ${activeDevice.deviceName} appears asleep or closed. STONE NEXUS dispatched a Wake-on-LAN packet and queued '$capability' for automatic execution when your Mac wakes."
                            msg.contains("POWERED_OFF_OR_UNREACHABLE") ->
                                "Your ${activeDevice.deviceName} is powered off or unreachable. STONE NEXUS cannot automatically start a powered-off computer."
                            else -> "Mac control failed: ${err.message}"
                        }
                        ToolExecutionResult.failure(formatted)
                    }
                )
            }
        })


        // 10.6. macOS Power State & Wake Query Tool
        register(object : AloneTool {
            override val name = "mac_power_status"
            override val description = "Check power state, lid status (clamshell), battery level, and wake-on-LAN status of paired MacBook."
            override val parameters = emptyMap<String, String>()
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val client = com.alone.nexus.client.StoneNexusClient.getInstance(context)
                val activeDevice = client.registry.getActiveDevice()
                    ?: client.registry.getAllDevices().firstOrNull { it.status == "ACTIVE" }
                    ?: return ToolExecutionResult.failure("No active macOS device connected via STONE Nexus.")

                val res = client.queryMacPowerState(activeDevice.deviceId)
                return res.fold(
                    onSuccess = { ps ->
                        val lidStr = if (ps.isClamshellClosed) " (Lid Closed)" else " (Lid Open)"
                        val summary = "Mac Power State (${activeDevice.deviceName}): ${ps.powerState}$lidStr, Battery: ${ps.batteryPercent}%, Wake for network access: ${if (ps.isWakeOnNetworkAccessEnabled) "Enabled" else "Off"}."
                        ToolExecutionResult.success(
                            output = JSONObject().put("powerState", ps.powerState).put("batteryPercent", ps.batteryPercent).put("clamshell", ps.isClamshellClosed).toString(),
                            voiceSummary = summary
                        )
                    },
                    onFailure = { err ->
                        ToolExecutionResult.failure("Could not query Mac power state: ${err.message}")
                    }
                )
            }
        })

        // 10.7. macOS Scheduled Local Automation Tool
        register(object : AloneTool {
            override val name = "mac_schedule_automation"
            override val description = "Schedule an automation task to be stored and executed locally on the Mac (e.g. check project folder, open app, or run tasks at a scheduled time or daily)."
            override val parameters = mapOf(
                "action" to "string",
                "appName" to "string",
                "delayMinutes" to "number",
                "repeatDaily" to "boolean"
            )
            override val requiredParameters = listOf("action")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val client = com.alone.nexus.client.StoneNexusClient.getInstance(context)
                val activeDevice = client.registry.getActiveDevice()
                    ?: client.registry.getAllDevices().firstOrNull { it.status == "ACTIVE" }
                    ?: return ToolExecutionResult.failure("No active macOS device connected via STONE Nexus.")

                val action = (args["action"] as? String)?.lowercase() ?: "mac.status"
                val delayMin = (args["delayMinutes"] as? Number)?.toLong() ?: 60L
                val repeatDaily = (args["repeatDaily"] as? Boolean) ?: false
                val runAt = System.currentTimeMillis() + (delayMin * 60 * 1000L)

                val capability = when {
                    action.contains("launch") || action.contains("open") -> "app.launch"
                    action.contains("status") -> "mac.status"
                    action.contains("file") || action.contains("folder") -> "files.list"
                    else -> action
                }

                val params = if (capability == "app.launch") {
                    val app = (args["appName"] as? String) ?: "Safari"
                    mapOf("appName" to if (app.contains(".")) app else "com.apple.$app")
                } else emptyMap()

                val res = client.scheduleAutomation(
                    deviceId = activeDevice.deviceId,
                    capability = capability,
                    parameters = params,
                    runAtMillis = runAt,
                    repeatDaily = repeatDaily
                )

                return res.fold(
                    onSuccess = { task ->
                        val stateStr = if (task.state.name == "SCHEDULED_LOCALLY") "stored directly on your Mac" else "queued in STONE NEXUS for your Mac"
                        val summary = "Automation for '$capability' has been $stateStr to run in $delayMin minutes${if (repeatDaily) " (recurring daily)" else ""}."
                        ToolExecutionResult.success(
                            output = JSONObject().put("taskId", task.id).put("state", task.state.name).toString(),
                            voiceSummary = summary
                        )
                    },
                    onFailure = { err ->
                        ToolExecutionResult.failure("Could not schedule Mac automation: ${err.message}")
                    }
                )
            }
        })

        // ==========================================
        // ACCESSIBILITY CAPABILITY SUITE TOOLS (Production Smart A11y Agent)
        // ==========================================

        // 11. accessibility.check_state (LOW Risk)
        register(object : AloneTool {
            override val name = "accessibility.check_state"
            override val description = "Check if Android AccessibilityService is enabled and connected for ALONE."
            override val parameters = emptyMap<String, String>()
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val stateMgr = com.alone.accessibility.AccessibilityStateManager.getInstance(context)
                val enabled = stateMgr.isAccessibilityServiceEnabled()
                val out = JSONObject().apply {
                    put("enabled", enabled)
                    put("state", stateMgr.serviceState.value.name)
                }.toString()
                return ToolExecutionResult.success(
                    output = out,
                    voiceSummary = if (enabled) "Accessibility service is active." else "Accessibility service is disabled."
                )
            }
        })

        // 12. accessibility.read_ui (LOW Risk)
        register(object : AloneTool {
            override val name = "accessibility.read_ui"
            override val description = "Read visible screen elements and texts via AccessibilityService."
            override val parameters = emptyMap<String, String>()
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    ?: return ToolExecutionResult.failure("Accessibility service is not active.")
                val elements = a11y.dumpScreenHierarchy()
                val array = JSONArray()
                for (el in elements.take(20)) {
                    array.put(JSONObject().apply {
                        put("text", el.text ?: "")
                        put("desc", el.contentDescription ?: "")
                        put("id", el.viewIdResourceName ?: "")
                        put("clickable", el.isClickable)
                    })
                }
                val out = JSONObject().apply {
                    put("total_elements", elements.size)
                    put("elements", array)
                }.toString()
                return ToolExecutionResult.success(output = out, voiceSummary = "Read ${elements.size} elements on screen.")
            }
        })

        // 13. accessibility.find_element (LOW Risk)
        register(object : AloneTool {
            override val name = "accessibility.find_element"
            override val description = "Find a UI element by text, resource ID, or content description."
            override val parameters = mapOf("target" to "string")
            override val requiredParameters = listOf("target")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val target = args["target"] as? String ?: return ToolExecutionResult.failure("Missing target")
                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    ?: return ToolExecutionResult.failure("Accessibility service is not active.")
                val node = a11y.findNodeByText(target) ?: a11y.findNodeById(target) ?: a11y.findNodeByDescription(target)
                return if (node != null) {
                    val out = JSONObject().apply {
                        put("found", true)
                        put("text", node.text?.toString() ?: "")
                        put("desc", node.contentDescription?.toString() ?: "")
                        put("clickable", node.isClickable)
                    }.toString()
                    ToolExecutionResult.success(output = out, voiceSummary = "Found element $target.")
                } else {
                    ToolExecutionResult.failure("Element '$target' not found on current screen.")
                }
            }
        })

        // 14. accessibility.click (MEDIUM Risk)
        register(object : AloneTool {
            override val name = "accessibility.click"
            override val description = "Click or tap a visible UI element by target text, ID, or coordinates."
            override val parameters = mapOf("target" to "string")
            override val requiredParameters = listOf("target")
            override val riskLevel = RiskLevel.MEDIUM

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val target = args["target"] as? String ?: return ToolExecutionResult.failure("Missing target")
                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    ?: return ToolExecutionResult.failure("Accessibility service is not active.")
                val clicked = a11y.clickByText(target) || a11y.clickById(target)
                return if (clicked) {
                    ToolExecutionResult.success(
                        output = JSONObject().put("status", "clicked").put("target", target).toString(),
                        voiceSummary = "Clicked $target."
                    )
                } else {
                    ToolExecutionResult.failure("Could not click '$target'.")
                }
            }
        })

        // 15. accessibility.type (MEDIUM Risk)
        register(object : AloneTool {
            override val name = "accessibility.type"
            override val description = "Type text into an active editable field or input target."
            override val parameters = mapOf("text" to "string", "target" to "string")
            override val requiredParameters = listOf("text")
            override val riskLevel = RiskLevel.MEDIUM

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val text = args["text"] as? String ?: return ToolExecutionResult.failure("Missing text")
                val target = args["target"] as? String
                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    ?: return ToolExecutionResult.failure("Accessibility service is not active.")
                val typed = a11y.typeText(text, target)
                return if (typed) {
                    ToolExecutionResult.success(
                        output = JSONObject().put("status", "typed").put("length", text.length).toString(),
                        voiceSummary = "Typed into field."
                    )
                } else {
                    ToolExecutionResult.failure("Failed to type text into active field.")
                }
            }
        })

        // 16. accessibility.scroll (LOW Risk)
        register(object : AloneTool {
            override val name = "accessibility.scroll"
            override val description = "Scroll active screen forward or backward."
            override val parameters = mapOf("forward" to "boolean")
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val forward = (args["forward"] as? Boolean) ?: true
                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    ?: return ToolExecutionResult.failure("Accessibility service is not active.")
                val scrolled = a11y.scroll(forward)
                return if (scrolled) {
                    ToolExecutionResult.success(
                        output = JSONObject().put("status", "scrolled").put("forward", forward).toString(),
                        voiceSummary = "Scrolled screen."
                    )
                } else {
                    ToolExecutionResult.failure("Could not scroll current screen.")
                }
            }
        })

        // 17. accessibility.swipe (MEDIUM Risk)
        register(object : AloneTool {
            override val name = "accessibility.swipe"
            override val description = "Perform directional gesture swipe across screen coordinates."
            override val parameters = mapOf(
                "start_x" to "number", "start_y" to "number",
                "end_x" to "number", "end_y" to "number"
            )
            override val requiredParameters = listOf("start_x", "start_y", "end_x", "end_y")
            override val riskLevel = RiskLevel.MEDIUM

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val startX = (args["start_x"] as? Number)?.toFloat() ?: return ToolExecutionResult.failure("Missing start_x")
                val startY = (args["start_y"] as? Number)?.toFloat() ?: return ToolExecutionResult.failure("Missing start_y")
                val endX = (args["end_x"] as? Number)?.toFloat() ?: return ToolExecutionResult.failure("Missing end_x")
                val endY = (args["end_y"] as? Number)?.toFloat() ?: return ToolExecutionResult.failure("Missing end_y")

                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    ?: return ToolExecutionResult.failure("Accessibility service is not active.")
                val swiped = a11y.performSwipe(startX, startY, endX, endY)
                return if (swiped) {
                    ToolExecutionResult.success(output = JSONObject().put("status", "swiped").toString())
                } else {
                    ToolExecutionResult.failure("Could not perform gesture swipe.")
                }
            }
        })

        // 19. nexus.device.list (LOW Risk)
        register(object : AloneTool {
            override val name = "nexus.device.list"
            override val description = "List all trusted and connected external devices (such as paired macOS laptops)."
            override val parameters = emptyMap<String, String>()
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val client = com.alone.nexus.client.StoneNexusClient.getInstance(context)
                val devices = client.registry.getAllDevices()
                val array = org.json.JSONArray()
                for (d in devices) {
                    val obj = org.json.JSONObject().apply {
                        put("deviceId", d.deviceId)
                        put("deviceName", d.deviceName)
                        put("platform", d.platform)
                        put("status", d.status)
                        put("scopes", org.json.JSONArray(d.grantedScopes))
                    }
                    array.put(obj)
                }
                return ToolExecutionResult.success(
                    output = org.json.JSONObject().put("devices", array).toString(),
                    voiceSummary = if (devices.isEmpty()) "No external devices are currently paired." else "Found ${devices.size} paired devices."
                )
            }
        })

        // 20. nexus.device.notify (MEDIUM Risk)
        register(object : AloneTool {
            override val name = "nexus.device.notify"
            override val description = "Deliver a notification banner to a connected macOS computer."
            override val parameters = mapOf("message" to "string", "title" to "string", "device_id" to "string")
            override val requiredParameters = listOf("message")
            override val riskLevel = RiskLevel.MEDIUM

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val message = args["message"] as? String ?: return ToolExecutionResult.failure("Missing message")
                val title = (args["title"] as? String) ?: "ALONE Android Brain"
                val client = com.alone.nexus.client.StoneNexusClient.getInstance(context)
                val devices = client.registry.getAllDevices().filter { it.status == "ACTIVE" }
                val targetDev = if (args["device_id"] != null) {
                    devices.find { it.deviceId == args["device_id"] }
                } else {
                    devices.firstOrNull()
                } ?: return ToolExecutionResult.failure("No active connected devices available to notify.")

                val res = client.executeRemoteOperation(
                    deviceId = targetDev.deviceId,
                    capability = "mac.notify",
                    parameters = mapOf("title" to title, "message" to message)
                )
                return if (res.isSuccess) {
                    ToolExecutionResult.success(
                        output = org.json.JSONObject().put("status", "delivered").put("device", targetDev.deviceName).toString(),
                        voiceSummary = "Notification sent to ${targetDev.deviceName}."
                    )
                } else {
                    ToolExecutionResult.failure("Failed: ${res.exceptionOrNull()?.message}")
                }
            }
        })

        // 21. nexus.device.status (LOW Risk)
        register(object : AloneTool {
            override val name = "nexus.device.status"
            override val description = "Query battery, OS version, and operational status of a connected Mac."
            override val parameters = mapOf("device_id" to "string")
            override val requiredParameters = emptyList<String>()
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val client = com.alone.nexus.client.StoneNexusClient.getInstance(context)
                val devices = client.registry.getAllDevices().filter { it.status == "ACTIVE" }
                val targetDev = if (args["device_id"] != null) {
                    devices.find { it.deviceId == args["device_id"] }
                } else {
                    devices.firstOrNull()
                } ?: return ToolExecutionResult.failure("No active connected devices available to query.")

                val res = client.executeRemoteOperation(
                    deviceId = targetDev.deviceId,
                    capability = "device.status.read",
                    parameters = null
                )
                return if (res.isSuccess) {
                    val opRes = res.getOrThrow()
                    ToolExecutionResult.success(
                        output = org.json.JSONObject(opRes.result ?: emptyMap<String, Any>()).toString(),
                        voiceSummary = "Received status from ${targetDev.deviceName}."
                    )
                } else {
                    ToolExecutionResult.failure("Failed: ${res.exceptionOrNull()?.message}")
                }
            }
        })

        // 18. accessibility.verify (LOW Risk)
        register(object : AloneTool {
            override val name = "accessibility.verify"
            override val description = "Verify that expected text or UI element is visible on screen."
            override val parameters = mapOf("expected_text" to "string")
            override val requiredParameters = listOf("expected_text")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val expected = args["expected_text"] as? String ?: return ToolExecutionResult.failure("Missing expected_text")
                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    ?: return ToolExecutionResult.failure("Accessibility service is not active.")
                val node = a11y.findNodeByText(expected)
                val verified = node != null
                return ToolExecutionResult.success(
                    output = JSONObject().put("verified", verified).put("target", expected).toString(),
                    voiceSummary = if (verified) "Verified: $expected is visible." else "Verification: $expected is not visible."
                )
            }
        })
        // 22. nexus.document.create (MEDIUM Risk - STONE Nexus 1.0)
        register(object : AloneTool {
            override val name = "nexus.document.create"
            override val description = "Create and save a document or research report on the authorized connected Mac."
            override val parameters = mapOf(
                "filename" to "string",
                "content" to "string",
                "folder" to "string",
                "device_id" to "string"
            )
            override val requiredParameters = listOf("filename", "content")
            override val riskLevel = RiskLevel.MEDIUM

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val filename = args["filename"] as? String ?: return ToolExecutionResult.failure("Missing filename")
                val content = args["content"] as? String ?: return ToolExecutionResult.failure("Missing content")
                val folder = args["folder"] as? String
                val adapter = com.alone.nexus.client.StoneNexusConnectionAdapter.getInstance(context)
                val targetDev = if (args["device_id"] != null) {
                    adapter.getConnectedDevices().find { it.deviceId == args["device_id"] }
                } else {
                    adapter.getActiveDevice()
                } ?: return ToolExecutionResult.failure("No active connected Mac available to save document.")

                val res = adapter.createDocumentOnMac(targetDev.deviceId, filename, content, folder)
                return if (res.isSuccess) {
                    val opRes = res.getOrThrow()
                    ToolExecutionResult.success(
                        output = (opRes.result ?: "{}").toString(),
                        voiceSummary = "Document $filename created successfully on ${targetDev.deviceName}."
                    )
                } else {
                    ToolExecutionResult.failure("Failed to create document: ${res.exceptionOrNull()?.message}")
                }
            }
        })

        // 23. nexus.document.verify (LOW Risk - STONE Nexus 1.0)
        register(object : AloneTool {
            override val name = "nexus.document.verify"
            override val description = "Verify that a document exists and has non-zero bytes on the connected Mac."
            override val parameters = mapOf("path" to "string", "expected_contains" to "string", "device_id" to "string")
            override val requiredParameters = listOf("path")
            override val riskLevel = RiskLevel.LOW

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val path = args["path"] as? String ?: return ToolExecutionResult.failure("Missing path")
                val expected = args["expected_contains"] as? String
                val adapter = com.alone.nexus.client.StoneNexusConnectionAdapter.getInstance(context)
                val targetDev = if (args["device_id"] != null) {
                    adapter.getConnectedDevices().find { it.deviceId == args["device_id"] }
                } else {
                    adapter.getActiveDevice()
                } ?: return ToolExecutionResult.failure("No active connected Mac available.")

                val res = adapter.verifyFileOnMac(targetDev.deviceId, path, expected)
                return if (res.isSuccess) {
                    ToolExecutionResult.success(
                        output = (res.getOrThrow().result ?: "{}").toString(),
                        voiceSummary = "File verified on ${targetDev.deviceName}."
                    )
                } else {
                    ToolExecutionResult.failure("File verification failed: ${res.exceptionOrNull()?.message}")
                }
            }
        })

        // 24. nexus.workflow.execute (HIGH Risk - Autonomous Multi-Step Engine)
        register(object : AloneTool {
            override val name = "nexus.workflow.execute"
            override val description = "Execute an end-to-end multi-step workflow (e.g. Research topic, generate report, and save to Mac)."
            override val parameters = mapOf("instruction" to "string")
            override val requiredParameters = listOf("instruction")
            override val riskLevel = RiskLevel.HIGH

            override suspend fun execute(context: Context, args: Map<String, Any?>): ToolExecutionResult {
                val instruction = args["instruction"] as? String ?: return ToolExecutionResult.failure("Missing instruction")
                val engine = com.alone.stone.core.StoneNexusEngine(context)
                val result = engine.executeTask(instruction)
                return if (result.finalState == com.alone.stone.core.NexusTaskState.SUCCEEDED) {
                    ToolExecutionResult.success(
                        output = result.toUserFacingMessage(),
                        voiceSummary = "Task completed: Report saved and verified on Mac."
                    )
                } else {
                    ToolExecutionResult.failure(result.toUserFacingMessage())
                }
            }
        })

    }
}
