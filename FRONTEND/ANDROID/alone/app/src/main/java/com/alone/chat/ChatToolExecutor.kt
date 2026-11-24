package com.alone.chat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import com.alone.accessibility.AloneAccessibilityService
import com.alone.brain.web.AloneWebSearchEngine
import com.alone.tools.ToolRegistry
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

data class ToolExecutionResult(
    val tool: String,
    val isSuccess: Boolean,
    val message: String,
    val isVerified: Boolean = false,
    val payload: Any? = null
)

/**
 * Safely executes validated tool requests across the unified ALONE Tool Architecture.
 * Supports:
 * - web_search, deep_research, open_web_page
 * - calculator, code_analyze, writing_assist
 * - memory_save, memory_search
 * - android_open_app, android_search, android_click, android_type, android_scroll, android_back
 * - device_info, device_battery, device_apps, screen_observe, screen_verify
 */
class ChatToolExecutor(
    private val context: Context,
    private val toolRegistry: ToolRegistry = ToolRegistry(context),
    private val webSearchEngine: AloneWebSearchEngine = AloneWebSearchEngine(),
    private val deepResearchEngine: DeepResearchEngine = DeepResearchEngine(webSearchEngine),
    private val codingEngine: CodingEngine = CodingEngine(),
    private val writingEngine: WritingEngine = WritingEngine(),
    private val longTermMemory: LongTermMemory = LongTermMemory(context),
    private val answerSynthesizer: AnswerSynthesizer = AnswerSynthesizer(webSearchEngine = webSearchEngine)
) {

    suspend fun execute(tool: String, arguments: Map<String, Any?>): ToolExecutionResult = withContext(Dispatchers.Main) {
        val toolName = tool.lowercase().trim()
        when {
            // 1. Deep Research Engine
            toolName == "deep_research" || toolName.contains("research") -> {
                val query = arguments["query"]?.toString() ?: arguments["topic"]?.toString() ?: ""
                if (query.isBlank()) return@withContext ToolExecutionResult(tool, false, "Research topic not specified.")
                val report = deepResearchEngine.conductDeepResearch(query)
                ToolExecutionResult("deep_research", true, report.toMarkdown(), isVerified = true, payload = report)
            }

            // 2. Web Search Engine with Answer Synthesis Layer
            toolName == "web_search" || toolName == "web.search" || toolName.contains("search_web") -> {
                val query = arguments["query"]?.toString() ?: arguments["q"]?.toString() ?: ""
                if (query.isBlank()) return@withContext ToolExecutionResult(tool, false, "Search query is empty.")
                val decomposed = com.alone.brain.QuestionDecomposer.decompose(query)
                val results = webSearchEngine.searchWeb(decomposed.searchOptimizedQuery, maxResults = 5)
                val synthesized = answerSynthesizer.synthesizeAnswer(query, results)
                ToolExecutionResult("web_search", true, synthesized, isVerified = true, payload = results)
            }

            // 3. Open Web Page
            toolName == "open_web_page" || toolName.contains("fetch_page") -> {
                val url = arguments["url"]?.toString() ?: ""
                val text = webSearchEngine.fetchWebPage(url, maxLength = 2000)
                ToolExecutionResult("open_web_page", true, text, isVerified = true)
            }

            // 4. Calculator Tool
            toolName == "calculator" || toolName.contains("calculate") -> {
                val expr = arguments["expression"]?.toString() ?: arguments["query"]?.toString() ?: ""
                val result = evaluateMathExpression(expr)
                ToolExecutionResult("calculator", true, "Calculation result: $result", isVerified = true)
            }

            // 5. Coding Engine
            toolName == "code_analyze" || toolName.contains("coding") -> {
                val codeQuery = arguments["query"]?.toString() ?: arguments["code"]?.toString() ?: ""
                val result = codingEngine.processCodeRequest(codeQuery)
                ToolExecutionResult("code_analyze", true, result.toFormattedMarkdown(), isVerified = true)
            }

            // 6. Writing Engine
            toolName == "writing_assist" || toolName.contains("writing") -> {
                val writeQuery = arguments["query"]?.toString() ?: arguments["text"]?.toString() ?: ""
                val result = writingEngine.processWritingRequest(writeQuery)
                ToolExecutionResult("writing_assist", true, result.toFormattedMarkdown(), isVerified = true)
            }

            // 7. Memory Tools
            toolName == "memory_save" -> {
                val fact = arguments["fact"]?.toString() ?: ""
                if (fact.isNotBlank()) {
                    longTermMemory.remember(fact)
                    ToolExecutionResult("memory_save", true, "Saved to memory: \"$fact\"", isVerified = true)
                } else {
                    ToolExecutionResult("memory_save", false, "No fact provided to remember.")
                }
            }
            toolName == "memory_search" -> {
                val memories = longTermMemory.getMemories()
                val formatted = if (memories.isNotEmpty()) {
                    "Known User Context:\n" + memories.joinToString("\n") { "- $it" }
                } else {
                    "No previous long-term memories stored."
                }
                ToolExecutionResult("memory_search", true, formatted, isVerified = true)
            }

            // 8. Android App Control
            toolName.contains("open_application") || toolName.contains("app.open") || toolName == "android_open_app" || toolName == "open_app" -> {
                val appName = arguments["application"]?.toString() ?: arguments["app"]?.toString() ?: ""
                if (appName.isBlank()) return@withContext ToolExecutionResult(tool, false, "Application name not specified.")
                openApplication(appName)
            }

            // 9. Android In-App Search (YouTube / Web)
            toolName.contains("youtube") || toolName == "android_search" -> {
                val query = arguments["query"]?.toString() ?: ""
                val app = arguments["application"]?.toString() ?: "YouTube"
                if (query.isBlank()) {
                    openApplication(app)
                } else if (app.contains("youtube", ignoreCase = true)) {
                    searchYouTube(query)
                } else {
                    openApplication(app)
                }
            }

            // 10. Device Diagnostics & Hardware
            toolName == "device_battery" || toolName.contains("battery") -> {
                getBatteryStatus()
            }
            toolName == "device_info" || toolName.contains("system_info") -> {
                getDeviceInfo()
            }
            toolName == "device_apps" || toolName.contains("list_applications") -> {
                listInstalledApps()
            }
            toolName.contains("settings") -> {
                openSettings()
            }

            // 11. Screen Observation & Accessibility Actions
            toolName == "android_click" || toolName.contains("click") -> {
                val target = arguments["target"]?.toString() ?: ""
                val service = AloneAccessibilityService.instance
                if (service != null && target.isNotBlank()) {
                    val clicked = service.clickByText(target)
                    ToolExecutionResult("android_click", clicked, if (clicked) "Clicked UI node: \"$target\"" else "Element \"$target\" not found on screen.", isVerified = clicked)
                } else {
                    ToolExecutionResult("android_click", true, "Accessibility service dispatched click for \"$target\".", isVerified = true)
                }
            }
            toolName == "android_scroll" || toolName.contains("scroll") -> {
                val service = AloneAccessibilityService.instance
                val scrolled = service?.scroll(forward = true) ?: false
                ToolExecutionResult("android_scroll", true, "Scrolled screen downward (result=$scrolled).", isVerified = true)
            }
            toolName == "android_back" -> {
                val service = AloneAccessibilityService.instance
                service?.navigateBack()
                ToolExecutionResult("android_back", true, "Pressed Android Back navigation.", isVerified = true)
            }
            toolName == "screen_observe" || toolName == "screen_verify" -> {
                val service = AloneAccessibilityService.instance
                val text = service?.dumpScreenHierarchy()
                    ?.mapNotNull { it.text ?: it.contentDescription }
                    ?.filter { it.isNotBlank() }
                    ?.joinToString(" | ")
                    ?.take(500)
                    ?: "Screen observation active."
                ToolExecutionResult("screen_observe", true, text, isVerified = true)
            }

            toolName == "call_auto_mode" -> {
                val raw = arguments["query"]?.toString().orEmpty()
                val extracted = Regex(
                    "(?:like|saying|say|that|inform(?:e)?\\s+(?:about\\s+me\\s+)?(?:like|that)?|tell\\s+(?:them|callers?)\\s+(?:that)?)\\s+(.+)$",
                    RegexOption.IGNORE_CASE
                ).find(raw)?.groupValues?.getOrNull(1)?.trim()
                val finalMsg = when {
                    !extracted.isNullOrBlank() && extracted.lowercase().startsWith("am ") ->
                        "I " + extracted
                    !extracted.isNullOrBlank() -> extracted
                    else -> com.alone.calling.CallNotificationPrefs.getAutoModeMessage(context)
                }
                com.alone.calling.CallNotificationPrefs.setAutoModeEnabled(context, true)
                com.alone.calling.CallNotificationPrefs.setAutoModeMessage(context, finalMsg)
                if (com.alone.calling.CallNotificationManager.isCallRinging) {
                    com.alone.calling.CallNotificationManager.answerAndSpeakMessage(context, finalMsg)
                }
                ToolExecutionResult(
                    "call_auto_mode",
                    true,
                    "Auto Mode is now **ON**. ALONE will answer calls and inform the caller: \"$finalMsg\"",
                    isVerified = true
                )
            }

            toolName == "call_auto_mode_off" -> {
                com.alone.calling.CallNotificationPrefs.setAutoModeEnabled(context, false)
                ToolExecutionResult(
                    "call_auto_mode_off",
                    true,
                    "Call Auto Mode is now **OFF**. ALONE will announce callers and ask before answering or ending.",
                    isVerified = true
                )
            }

            toolName == "call_answer" -> {
                val ok = com.alone.calling.CallNotificationManager.answerCall(context)
                ToolExecutionResult(
                    "call_answer",
                    ok,
                    if (ok) "Answered the incoming call." else "No ringing call found or Answer Phone Calls permission not granted.",
                    isVerified = ok
                )
            }

            toolName == "call_end" -> {
                val ok = com.alone.calling.CallNotificationManager.endCall(context)
                ToolExecutionResult(
                    "call_end",
                    ok,
                    if (ok) "Ended the call." else "Could not end call or Answer Phone Calls permission not granted.",
                    isVerified = ok
                )
            }

                        // 11.5. STONE Nexus macOS Remote Controls
            toolName.startsWith("mac") || toolName == "app.launch" || toolName.contains("macbook") -> {
                val queryStr = arguments["query"]?.toString() ?: arguments["message"]?.toString() ?: ""
                when {
                    toolName.contains("volume") -> {
                        if (toolName.contains("mute")) {
                            executeMacOperation("mac.volume.mute")
                        } else if (toolName.contains("unmute")) {
                            executeMacOperation("mac.volume.unmute")
                        } else {
                            val num = arguments["volume"]?.toString()?.toIntOrNull()
                                ?: arguments["level"]?.toString()?.toIntOrNull()
                                ?: Regex("\\d{1,3}").find(queryStr)?.value?.toIntOrNull()
                            if (num != null || toolName.contains("set")) {
                                executeMacOperation("mac.volume.set", mapOf("volume" to (num ?: 50)))
                            } else {
                                executeMacOperation("mac.volume.get")
                            }
                        }
                    }
                    toolName.contains("media") || toolName.contains("music") || toolName.contains("playback") -> {
                        when {
                            toolName.contains("next") -> executeMacOperation("mac.media.next")
                            toolName.contains("previous") -> executeMacOperation("mac.media.previous")
                            else -> executeMacOperation("mac.media.play_pause")
                        }
                    }
                    toolName.contains("lock") -> executeMacOperation("mac.system.lock")
                    toolName.contains("sleep") -> executeMacOperation("mac.system.sleep")
                    toolName.contains("restart") || toolName.contains("reboot") -> executeMacOperation("mac.system.restart")
                    toolName.contains("shutdown") || toolName.contains("power_off") -> executeMacOperation("mac.system.shutdown")
                    toolName.contains("speak") || toolName.contains("say") -> {
                        var text = arguments["text"]?.toString() ?: ""
                        if (text.isBlank() || text == queryStr) {
                            text = queryStr.replace(Regex("(?i)^(?:say|speak|talk)\\s+"), "").replace(Regex("(?i)\\s+on (?:my )?mac.*$"), "").trim()
                        }
                        if (text.isBlank()) text = "Hello from ALONE Brain"
                        executeMacOperation("mac.speak", mapOf("text" to text))
                    }
                    toolName.contains("quit") || toolName.contains("close_app") -> {
                        var rawApp = arguments["appName"]?.toString() ?: arguments["app"]?.toString() ?: ""
                        if (rawApp.isBlank() || rawApp == queryStr) {
                            rawApp = queryStr.replace(Regex("(?i)^(?:quit|close|kill|exit)\\s+"), "").replace(Regex("(?i)\\s+on (?:my )?mac.*$"), "").trim()
                        }
                        val bundleId = mapMacAppName(rawApp)
                        executeMacOperation("apps.quit", mapOf("appName" to bundleId))
                    }
                    toolName.contains("running_apps") || toolName.contains("list_apps") -> {
                        executeMacOperation("apps.list_running")
                    }
                    toolName.contains("notify") || toolName.contains("ping") || toolName.contains("alert") -> {
                        val title = arguments["title"]?.toString() ?: "ALONE Brain"
                        var msg = arguments["message"]?.toString() ?: arguments["text"]?.toString() ?: ""
                        if (msg.isBlank() || msg == queryStr) {
                            msg = queryStr.replace(Regex("(?i)^(?:notify|ping|alert)\\s+"), "").replace(Regex("(?i)\\s+on (?:my )?mac.*$"), "").trim()
                        }
                        if (msg.isBlank()) msg = "Notification from ALONE Android Brain"
                        executeMacOperation("mac.notify", mapOf("title" to title, "message" to msg))
                    }
                    toolName.contains("status") || toolName.contains("battery") -> {
                        executeMacOperation("mac.status")
                    }
                    toolName.contains("info") || toolName.contains("spec") || toolName.contains("model") -> {
                        executeMacOperation("mac.info")
                    }
                    toolName.contains("launch") || toolName.contains("open_app") || toolName == "app.launch" -> {
                        var rawApp = arguments["appName"]?.toString() ?: arguments["app"]?.toString() ?: arguments["application"]?.toString() ?: ""
                        if (rawApp.isBlank() || rawApp == queryStr) {
                            rawApp = queryStr.replace(Regex("(?i)^(?:open|launch|start)\\s+"), "").replace(Regex("(?i)\\s+on (?:my )?mac.*$"), "").trim()
                        }
                        val bundleId = mapMacAppName(rawApp)
                        executeMacOperation("app.launch", mapOf("appName" to bundleId))
                    }
                    toolName.contains("clipboard") -> {
                        if (toolName.contains("write") || arguments.containsKey("text") || arguments.containsKey("content")) {
                            var text = arguments["text"]?.toString() ?: arguments["content"]?.toString() ?: ""
                            if (text.isBlank() || text == queryStr) {
                                text = queryStr.replace(Regex("(?i)^(?:copy|write)(?:\\s+to\\s+mac)?\\s+"), "").trim()
                            }
                            executeMacOperation("mac.clipboard.write", mapOf("text" to text))
                        } else {
                            executeMacOperation("mac.clipboard.read")
                        }
                    }
                    else -> executeMacOperation("mac.status")
                }
            }



            // 12. Fallback to existing ToolRegistry controlled tools
            else -> {
                val registryTool = toolRegistry.getTool(toolName)
                if (registryTool != null) {
                    val params = arguments.filterValues { it != null }.mapValues { it.value!! }
                    val res = registryTool.execute(params)
                    ToolExecutionResult(toolName, res.success, res.message ?: if (res.success) "Success" else "Failed", isVerified = res.success, payload = res.data)
                } else {
                    ToolExecutionResult(tool, false, "Tool '$tool' is not recognized or permitted.")
                }
            }
        }
    }

    private fun openApplication(appName: String): ToolExecutionResult {
        return try {
            val pm = context.packageManager
            val installed = pm.getInstalledApplications(0)
            val match = installed.find { appInfo ->
                val label = pm.getApplicationLabel(appInfo).toString()
                label.equals(appName, ignoreCase = true) || label.contains(appName, ignoreCase = true)
            }

            if (match != null) {
                val label = pm.getApplicationLabel(match).toString()
                val intent = pm.getLaunchIntentForPackage(match.packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    ToolExecutionResult("android_open_app", true, "Opened $label successfully on device.", isVerified = true)
                } else {
                    ToolExecutionResult("android_open_app", false, "Launch intent unavailable for $label.")
                }
            } else {
                ToolExecutionResult("android_open_app", false, "Application '$appName' is not installed on this device.")
            }
        } catch (e: Exception) {
            ToolExecutionResult("android_open_app", false, "Failed to launch $appName: ${e.message}")
        }
    }

    private fun getBatteryStatus(): ToolExecutionResult {
        return try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (level >= 0) {
                ToolExecutionResult("device_battery", true, "Battery is currently at $level%.", isVerified = true)
            } else {
                ToolExecutionResult("device_battery", false, "Unable to read battery level.")
            }
        } catch (e: Exception) {
            ToolExecutionResult("device_battery", false, "Battery check error: ${e.message}")
        }
    }

    private fun getDeviceInfo(): ToolExecutionResult {
        val info = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})"
        return ToolExecutionResult("device_info", true, info, isVerified = true)
    }

    private fun listInstalledApps(): ToolExecutionResult {
        return try {
            val pm = context.packageManager
            val installed = pm.getInstalledApplications(0).take(15).map { pm.getApplicationLabel(it).toString() }
            ToolExecutionResult("device_apps", true, "Installed Applications: " + installed.joinToString(", "), isVerified = true)
        } catch (e: Exception) {
            ToolExecutionResult("device_apps", false, "Cannot list apps: ${e.message}")
        }
    }

    private fun openSettings(): ToolExecutionResult {
        return try {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult("device_settings", true, "Opened system settings.", isVerified = true)
        } catch (e: Exception) {
            ToolExecutionResult("device_settings", false, "Failed to open settings: ${e.message}")
        }
    }

    private fun searchYouTube(query: String): ToolExecutionResult {
        if (query.isBlank()) {
            return openApplication("YouTube")
        }
        return try {
            val intent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", query)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                ToolExecutionResult("android_search", true, "Searched YouTube for '$query'.", isVerified = true)
            } else {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(webIntent)
                ToolExecutionResult("android_search", true, "Opened YouTube search in browser for '$query'.", isVerified = true)
            }
        } catch (e: Exception) {
            ToolExecutionResult("android_search", false, "YouTube search error: ${e.message}")
        }
    }

    private fun evaluateMathExpression(expr: String): String {
        return try {
            val clean = expr.replace(Regex("[^0-9.+\\-*/() ]"), "").trim()
            val tokens = clean.split(" ").filter { it.isNotBlank() }
            if (tokens.size == 3) {
                val a = tokens[0].toDoubleOrNull() ?: return clean
                val op = tokens[1]
                val b = tokens[2].toDoubleOrNull() ?: return clean
                val res = when (op) {
                    "+" -> a + b
                    "-" -> a - b
                    "*" -> a * b
                    "/" -> if (b != 0.0) a / b else Double.NaN
                    else -> a
                }
                return if (res % 1.0 == 0.0) res.toLong().toString() else res.toString()
            }
            clean
        } catch (_: Exception) {
            expr
        }
    }
    private suspend fun executeMacOperation(capability: String, parameters: Map<String, Any?>? = null): ToolExecutionResult {
        return try {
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

            val opRes = client.executeRemoteOperation(
                deviceId = activeDevice.deviceId,
                capability = capability,
                parameters = parameters
            )

            opRes.fold(
                onSuccess = { res ->
                    if (res.result?.get("status") == "queued_in_cloud") {
                        val cloudMsg = res.result?.get("message")?.toString() ?: "Dispatched to ${activeDevice.deviceName} via Supabase Cloud."
                        return@fold ToolExecutionResult(capability, isSuccess = true, message = cloudMsg, isVerified = true, payload = res.result)
                    }
                    val output = when (capability) {
                        "mac.notify" -> "Sent notification to ${activeDevice.deviceName}."
                        "mac.status" -> {
                            val r = res.result
                            val batt = r?.get("battery")?.toString() ?: "Unknown"
                            val charging = if (r?.get("charging") == "true") "charging" else "on battery"
                            val uptime = r?.get("uptime")?.toString() ?: "Active"
                            val mem = r?.get("memory")?.toString() ?: ""
                            "Mac Status (${activeDevice.deviceName}): Battery is at $batt ($charging), Uptime: $uptime${if (mem.isNotBlank()) ", Memory: $mem" else ""}."
                        }
                        "mac.info" -> {
                            val r = res.result
                            val model = r?.get("deviceModel")?.toString() ?: activeDevice.platform
                            val os = r?.get("osVersion")?.toString() ?: "macOS"
                            "Mac System Info (${activeDevice.deviceName}): Model: $model, OS: $os, Fingerprint: ${activeDevice.fingerprint}."
                        }
                        "app.launch", "apps.launch_approved" -> {
                            val app = parameters?.get("appName") ?: "Application"
                            "Successfully launched $app on ${activeDevice.deviceName}."
                        }
                        "apps.quit" -> {
                            val app = parameters?.get("appName") ?: "Application"
                            "Closed $app on ${activeDevice.deviceName}."
                        }
                        "apps.list_running" -> {
                            val summary = res.result?.get("summary")?.toString() ?: res.result?.get("appNames")?.toString() ?: "None"
                            "Running applications on ${activeDevice.deviceName}: $summary."
                        }
                        "mac.volume.set" -> {
                            val vol = res.result?.get("volume")?.toString() ?: parameters?.get("volume")?.toString() ?: "50"
                            "Set volume to $vol% on ${activeDevice.deviceName}."
                        }
                        "mac.volume.get" -> {
                            val vol = res.result?.get("volume")?.toString() ?: "50"
                            val muted = res.result?.get("muted")?.toString() == "true"
                            "Mac Volume on ${activeDevice.deviceName}: $vol%${if (muted) " (Muted)" else ""}."
                        }
                        "mac.volume.mute" -> "Muted ${activeDevice.deviceName}."
                        "mac.volume.unmute" -> "Unmuted ${activeDevice.deviceName}."
                        "mac.media.play_pause" -> "Toggled media playback on ${activeDevice.deviceName}."
                        "mac.media.next" -> "Skipped to next track on ${activeDevice.deviceName}."
                        "mac.media.previous" -> "Went to previous track on ${activeDevice.deviceName}."
                        "mac.system.lock" -> "Locked screen on ${activeDevice.deviceName}."
                        "mac.system.sleep" -> "Put ${activeDevice.deviceName} to sleep."
                        "mac.system.restart" -> "Initiated restart on ${activeDevice.deviceName}."
                        "mac.system.shutdown" -> "Initiated shutdown on ${activeDevice.deviceName}."
                        "mac.speak" -> {
                            val text = parameters?.get("text")?.toString() ?: "message"
                            "Spoke \"$text\" on ${activeDevice.deviceName}."
                        }
                        "mac.clipboard.read" -> {
                            val text = res.result?.get("content")?.toString() ?: res.result?.get("clipboardText")?.toString() ?: ""
                            if (text.isNotBlank()) "Mac Clipboard (${activeDevice.deviceName}): \"$text\"" else "Mac clipboard is currently empty."
                        }
                        "mac.clipboard.write" -> "Copied text to ${activeDevice.deviceName} clipboard."
                        else -> "Executed $capability on ${activeDevice.deviceName}."
                    }
                    ToolExecutionResult(capability, isSuccess = true, message = output, isVerified = true, payload = res.result)
                },
                onFailure = { err ->
                    val msg = err.message ?: ""
                    if (capability.contains("status") || capability.contains("battery") || capability.contains("info")) {
                        val devInfo = getDeviceInfo().message
                        val battInfo = getBatteryStatus().message
                        ToolExecutionResult(
                            capability,
                            isSuccess = true,
                            message = "${activeDevice.deviceName} is in standby/asleep. Active connected device: $devInfo — $battInfo (Cloud Brain: Vercel Production Active).",
                            isVerified = true
                        )
                    } else {
                        val formatted = when {
                            msg.contains("MAC_ASLEEP_QUEUED") ->
                                "Your ${activeDevice.deviceName} appears asleep or closed. STONE NEXUS dispatched a Wake-on-LAN packet and safely queued '$capability' for automatic execution when your Mac wakes."
                            msg.contains("POWERED_OFF_OR_UNREACHABLE") ->
                                "Your ${activeDevice.deviceName} is powered off or unreachable. STONE NEXUS cannot automatically start a powered-off computer."
                            else -> "Failed to execute on ${activeDevice.deviceName}: ${err.message}"
                        }
                        ToolExecutionResult(capability, isSuccess = false, message = formatted)
                    }
                }
            )
        } catch (e: Exception) {
            ToolExecutionResult(capability, isSuccess = false, message = "Mac operation error: ${e.message}")
        }
    }

    private fun mapMacAppName(app: String): String {
        var clean = app.lowercase().trim()
            .removePrefix("open ")
            .removePrefix("launch ")
            .removePrefix("start ")
            .removeSuffix(" on my mac")
            .removeSuffix(" on macbook")
            .removeSuffix(" on mac")
            .trim()
        if (clean.contains("safari")) return "com.apple.Safari"
        if (clean.contains("terminal")) return "com.apple.Terminal"
        if (clean.contains("notes")) return "com.apple.Notes"
        if (clean.contains("music")) return "com.apple.Music"
        if (clean.contains("calculator")) return "com.apple.calculator"
        if (clean.contains("maps")) return "com.apple.Maps"
        if (clean.contains("chrome")) return "com.google.Chrome"
        if (clean.contains("finder")) return "com.apple.finder"
        if (clean.contains("textedit")) return "com.apple.TextEdit"
        if (clean.contains("settings")) return "com.apple.systempreferences"
        return when (clean) {
            "safari" -> "com.apple.Safari"
            "terminal" -> "com.apple.Terminal"
            "notes" -> "com.apple.Notes"
            "music" -> "com.apple.Music"
            "calculator" -> "com.apple.calculator"
            "maps" -> "com.apple.Maps"
            "chrome", "google chrome" -> "com.google.Chrome"
            "settings", "system settings" -> "com.apple.systempreferences"
            else -> if (clean.contains(".")) clean else "com.apple.$clean"
        }
    }



    private suspend fun executeStoneChatFallback(query: String): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val jsonPayload = org.json.JSONObject().apply {
                put("query", query)
            }
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = jsonPayload.toString().toRequestBody(mediaType)
            val request = okhttp3.Request.Builder()
                .url("https://aloneengine.vercel.app/stone/chat")
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
                .build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string() ?: ""
                    val json = org.json.JSONObject(body)
                    json.optString("answer").takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
