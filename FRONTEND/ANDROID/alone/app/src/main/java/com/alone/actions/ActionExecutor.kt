package com.alone.actions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.alone.brain.StructuredIntent

class ActionExecutor(
    private val context: Context,
    private val registry: ActionRegistry,
    val mistralClient: com.alone.brain.MistralClient = com.alone.brain.MistralClient(),
    val toolRegistry: com.alone.tools.ToolRegistry = com.alone.tools.ToolRegistry(context, mistralClient)
) {

    companion object {
        private const val TAG = "ActionExecutor"
    }

    private val openAppAction = OpenAppAction(context)
    private val closeAppAction = CloseAppAction(context)
    private val systemInfoAction = SystemInfoAction(context)
    private val flashlightAction = FlashlightAction(context)
    private val deviceControlAgent = com.alone.agent.device.DeviceControlAgent(context)
    val liveScreenAgent = com.alone.agent.screen.LiveScreenAgent(context)
    val intentRouter = com.alone.brain.boundary.IntentRouter(context)
    val actionValidator = com.alone.brain.boundary.ActionValidator(context)
    var lastAssistantResult: com.alone.assistant.results.AssistantResult? = null
        private set

    fun execute(intent: StructuredIntent): ActionResult {
        Log.i(TAG, "Executing intent: ${intent.intent} (Target: ${intent.target})")

        // 1. Strict allowlist security check
        if (!registry.isRegistered(intent.intent)) {
            Log.w(TAG, "Action denied: ${intent.intent} not in registry.")
            return ActionResult(
                success = false,
                action = intent.intent,
                message = "Action denied by security registry."
            )
        }

        // 1b. Phase 15.18 Action Validation Boundary
        val validation = actionValidator.validateIntent(intent)
        if (!validation.isValid) {
            Log.w(TAG, "Action validation failed at ${validation.stage}: ${validation.reason}")
            return ActionResult(
                success = false,
                action = intent.intent,
                message = validation.reason ?: "Action rejected by security boundary."
            )
        }

        // 1c. Sensitive Application Safety Policy
        val sensitiveAppDetector = com.alone.security.SensitiveAppDetector.getInstance(context)
        val restrictedModeManager = com.alone.security.RestrictedModeManager.getInstance(context)
        val currentForegroundPkg = com.alone.accessibility.AloneAccessibilityService.instance?.currentForegroundPackage ?: ""

        val isSensitiveContext = restrictedModeManager.currentMode == com.alone.security.RestrictedMode.SENSITIVE_APP ||
                sensitiveAppDetector.isSensitive(currentForegroundPkg)

        if (isSensitiveContext) {
            val isSafeLaunch = intent.intent == "OPEN_APPLICATION" || intent.intent == "LAUNCH_APP"
            if (!isSafeLaunch) {
                Log.w(TAG, "Action denied: automated actions inside sensitive apps are restricted for security.")
                return ActionResult(
                    success = false,
                    action = intent.intent,
                    message = "I can open the application, but ALONE has restricted automation inside sensitive financial and security applications for your privacy."
                )
            }
        }

        return try {
            when (intent.intent) {
                "OPEN_APPLICATION" -> {
                    val target = intent.target ?: "Application"
                    val query = intent.parameters["query"] as? String
                    if (!query.isNullOrBlank()) {
                        openAppAction.executeSearch(target, query)
                    } else {
                        openAppAction.execute(target)
                    }
                }
                "OPEN_AND_SEARCH" -> {
                    val app = (intent.parameters["app"] as? String) ?: intent.target ?: "YouTube"
                    val query = (intent.parameters["query"] as? String) ?: intent.target ?: intent.raw_text
                    openAppAction.executeSearch(app, query)
                }
                "YOUTUBE_SEARCH" -> {
                    val query = (intent.parameters["query"] as? String) ?: intent.target ?: intent.raw_text
                    openAppAction.executeSearch("YouTube", query)
                }
                "CLOSE_APPLICATION" -> {
                    val target = intent.target ?: "Application"
                    closeAppAction.execute(target)
                }
                "SYSTEM_INFO" -> {
                    systemInfoAction.execute(intent.raw_text)
                }
                "BATTERY_INFO" -> {
                    systemInfoAction.getBatteryInfo()
                }
                "TIME_INFO" -> {
                    systemInfoAction.getTimeInfo()
                }
                "FLASHLIGHT_CONTROL" -> {
                    val enable = intent.target?.uppercase() == "ON"
                    flashlightAction.execute(enable)
                }
                "ASSISTANT_INFO" -> {
                    ActionResult(
                        success = true,
                        action = "ASSISTANT_INFO",
                        message = intent.target ?: "I am ALONE, your system-level AI assistant. How can I help you?"
                    )
                }
                "SEARCH_WEB" -> {
                    val query = intent.target ?: ""
                    val searchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$query")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(searchIntent)
                    ActionResult(
                        success = true,
                        action = "SEARCH_WEB",
                        message = "Searching Google for $query."
                    )
                }
                "SCREEN_CAPABILITIES" -> {
                    liveScreenAgent.executeScreenAction("CAPABILITIES")
                }
                "SCREEN_READ" -> {
                    liveScreenAgent.executeScreenAction("READ_SCREEN")
                }
                "SCREEN_CONTROL" -> {
                    val act = (intent.parameters["action"] as? String) ?: "CLICK"
                    liveScreenAgent.executeScreenAction(act, intent.target, intent.parameters)
                }
                "APP_DISCOVER" -> {
                    liveScreenAgent.executeScreenAction("CAPABILITIES")
                }
                "APP_SEARCH" -> {
                    val q = (intent.parameters["query"] as? String) ?: intent.target ?: ""
                    val app = (intent.parameters["app"] as? String) ?: if (intent.target != q) intent.target else null
                    if (!app.isNullOrBlank()) {
                        openAppAction.executeSearch(app, q)
                    } else {
                        liveScreenAgent.appDiscoveryAgent.executeInAppSearch(q)
                    }
                }
                "APP_CONTROL" -> {
                    val target = intent.target ?: (intent.parameters["target"] as? String) ?: ""
                    liveScreenAgent.appDiscoveryAgent.matchAndExecuteCapability(target)
                }
                "SCREEN_QUERY" -> {
                    val liveSummary = liveScreenAgent.readScreen()
                    if (liveSummary.isNotBlank() && !liveSummary.contains("cannot detect")) {
                        ActionResult(
                            success = true,
                            action = "SCREEN_QUERY",
                            message = liveSummary
                        )
                    } else {
                        val screenText = com.alone.assistant.AssistantManager.instance?.lastScreenText ?: ""
                        val preview = screenText.lines()
                            .map { it.trim() }
                            .filter { it.isNotBlank() && it.length > 2 }
                            .take(5)
                            .joinToString(". ")
                        val message = if (preview.isNotBlank()) {
                            "On your screen, I see: $preview"
                        } else {
                            "I see your screen. Ask me anything about what's displayed."
                        }
                        ActionResult(
                            success = true,
                            action = "SCREEN_QUERY",
                            message = message
                        )
                    }
                }
                "SYSTEM_NAV" -> {
                    val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    val direction = intent.target ?: "BACK"
                    val success = when (direction.uppercase()) {
                        "BACK" -> a11y?.navigateBack() ?: false
                        "HOME" -> a11y?.navigateHome() ?: false
                        "RECENTS" -> a11y?.openRecents() ?: false
                        "NOTIFICATIONS" -> a11y?.openNotifications() ?: false
                        else -> false
                    }
                    ActionResult(
                        success = success,
                        action = "SYSTEM_NAV",
                        message = if (success) "Navigated $direction." else "Could not perform navigation."
                    )
                }
                "SCROLL_SCREEN" -> {
                    val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                    val forward = intent.target?.uppercase() != "UP"
                    val success = a11y?.scroll(forward) ?: false
                    ActionResult(
                        success = success,
                        action = "SCROLL_SCREEN",
                        message = if (success) "Scrolled ${if (forward) "down" else "up"}." else "Could not scroll."
                    )
                }
                "DEVICE_CONTROL" -> {
                    deviceControlAgent.handleIntent(intent)
                }
                "OPEN_WEBSITE", "FIND_AND_OPEN_WEBSITE" -> {
                    val query = intent.target ?: (intent.parameters["query"] as? String) ?: intent.raw_text
                    val result = kotlinx.coroutines.runBlocking {
                        com.alone.brain.web.WebsiteResolver.resolveAndOpen(context, query)
                    }
                    lastAssistantResult = result.card
                    if (result.card != null) {
                        com.alone.brain.response.ConversationContext.instance.recordResult(result.card)
                    }
                    ActionResult(
                        success = result.success,
                        action = "OPEN_WEBSITE",
                        message = result.spokenResponse
                    )
                }
                "ALONE_SETTINGS" -> {
                    val action = (intent.parameters["action"] as? String) ?: intent.target ?: "OPEN_SETTINGS"
                    when (action.uppercase()) {
                        "DISABLE_WAKE_WORD" -> {
                            val controller = com.alone.assistant.AloneAssistantController.getOrCreate(context)
                            controller.isBackgroundWakeWordEnabled = false
                            controller.wakeWordManager.pause()
                            ActionResult(
                                success = true,
                                action = "ALONE_SETTINGS",
                                message = "I have turned off the background Hey ALONE wake word detector."
                            )
                        }
                        "ENABLE_WAKE_WORD" -> {
                            val controller = com.alone.assistant.AloneAssistantController.getOrCreate(context)
                            controller.isBackgroundWakeWordEnabled = true
                            controller.wakeWordManager.resume()
                            ActionResult(
                                success = true,
                                action = "ALONE_SETTINGS",
                                message = "Hey ALONE background wake word is now enabled and actively listening."
                            )
                        }
                        "CHECK_PERMISSIONS" -> {
                            val pm = com.alone.permissions.PermissionManager(context)
                            val mic = pm.hasRecordAudioPermission()
                            val notif = pm.hasNotificationPermission()
                            val summary = "Microphone: ${if (mic) "Active" else "Missing"}, Notifications: ${if (notif) "Active" else "Disabled"}."
                            ActionResult(
                                success = true,
                                action = "ALONE_SETTINGS",
                                message = "ALONE system permissions: $summary"
                            )
                        }
                        "SET_DEFAULT_ASSISTANT" -> {
                            com.alone.assistant.AloneAssistantRoleManager(context).openAssistantSettings()
                            ActionResult(
                                success = true,
                                action = "ALONE_SETTINGS",
                                message = "Opening Android Assistant settings so you can set ALONE as your default assistant."
                            )
                        }
                        else -> {
                            try {
                                val intentApp = android.content.Intent(context, com.alone.MainActivity::class.java).apply {
                                    flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                                }
                                context.startActivity(intentApp)
                                ActionResult(
                                    success = true,
                                    action = "ALONE_SETTINGS",
                                    message = "Opening ALONE application settings."
                                )
                            } catch (e: Exception) {
                                ActionResult(
                                    success = false,
                                    action = "ALONE_SETTINGS",
                                    message = "Could not open ALONE settings: ${e.message}"
                                )
                            }
                        }
                    }
                }
                "SEARCH_CONTACTS" -> {
                    val name = intent.target ?: (intent.parameters["name"] as? String) ?: ""
                    val res = toolRegistry.contactsProvider.searchContacts(name)
                    lastAssistantResult = res
                    com.alone.brain.response.ConversationContext.instance.recordResult(res)
                    ActionResult(
                        success = res.isSuccess,
                        action = "SEARCH_CONTACTS",
                        message = res.voiceExplanation
                    )
                }
                "SEARCH_CALENDAR" -> {
                    val query = intent.target.takeIf { it != "upcoming" }
                    val res = toolRegistry.calendarProvider.queryEvents(query)
                    lastAssistantResult = res
                    com.alone.brain.response.ConversationContext.instance.recordResult(res)
                    ActionResult(
                        success = res.isSuccess,
                        action = "SEARCH_CALENDAR",
                        message = res.voiceExplanation
                    )
                }
                "CREATE_CALENDAR_EVENT" -> {
                    val title = intent.target ?: (intent.parameters["title"] as? String) ?: "New Meeting"
                    val startTime = (intent.parameters["startTime"] as? Long) ?: (System.currentTimeMillis() + 3600_000L)
                    val res = toolRegistry.calendarProvider.stageCalendarEvent(title, startTime)
                    lastAssistantResult = res
                    com.alone.brain.response.ConversationContext.instance.recordResult(res)
                    ActionResult(
                        success = res.isSuccess,
                        action = "CREATE_CALENDAR_EVENT",
                        message = res.voiceExplanation
                    )
                }
                "ANALYZE_SCREEN" -> {
                    val res = toolRegistry.screenProvider.analyzeCurrentScreen()
                    lastAssistantResult = res
                    com.alone.brain.response.ConversationContext.instance.recordResult(res)
                    ActionResult(
                        success = res.isSuccess,
                        action = "ANALYZE_SCREEN",
                        message = res.voiceExplanation
                    )
                }
                "CONFIRM_ACTION" -> {
                    val title = (intent.parameters["title"] as? String) ?: intent.target ?: "Event"
                    val startTime = (intent.parameters["startTime"] as? Long) ?: (System.currentTimeMillis() + 3600_000L)
                    val res = toolRegistry.calendarProvider.insertEvent(title, startTime)
                    lastAssistantResult = res
                    ActionResult(
                        success = res.isSuccess,
                        action = "CONFIRM_ACTION",
                        message = res.voiceExplanation
                    )
                }
                "CANCEL_ACTION" -> {
                    val res = com.alone.assistant.results.AssistantResult.conversational("Understood, I cancelled that action.")
                    lastAssistantResult = res
                    ActionResult(
                        success = true,
                        action = "CANCEL_ACTION",
                        message = "Action cancelled."
                    )
                }
                "OPEN_RESULT_ITEM" -> {
                    val rawUri = (intent.parameters["uri"] as? String) ?: ""
                    val title = intent.target ?: "Item"
                    if (rawUri.isNotBlank()) {
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse(rawUri)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(viewIntent)
                        val res = com.alone.assistant.results.AssistantResult.conversational("Opening $title.")
                        lastAssistantResult = res
                        ActionResult(success = true, action = "OPEN_RESULT_ITEM", message = "Opening $title.")
                    } else {
                        ActionResult(success = false, action = "OPEN_RESULT_ITEM", message = "Could not open $title.")
                    }
                }
                "CALL_CONTACT" -> {
                    val phone = (intent.parameters["phone_number"] ?: intent.parameters["phone"]) as? String
                    val name = intent.target
                        ?: (intent.parameters["contact_name"] ?: intent.parameters["name"]) as? String
                        ?: "Contact"
                    val openPhone = (intent.parameters["open_phone"] as? Boolean) ?: false
                    val directCall = (intent.parameters["direct_call"] as? Boolean) ?: true
                    val rawMode = (intent.parameters["mode"] as? String)?.uppercase()

                    val mode = when {
                        rawMode == "OPEN_PHONE" || (openPhone && !directCall) -> com.alone.calling.CallMode.OPEN_PHONE
                        rawMode == "OPEN_PHONE_AND_CALL" || (openPhone && directCall) -> com.alone.calling.CallMode.OPEN_PHONE_AND_CALL
                        else -> com.alone.calling.CallMode.DIRECT_CALL
                    }

                    val callResult = com.alone.calling.CallController.getInstance(context).handleCallRequest(
                        contactName = name,
                        mode = mode,
                        explicitPhoneNumber = phone?.takeIf { it.isNotBlank() }
                    )

                    lastAssistantResult = com.alone.assistant.results.AssistantResult.conversational(callResult.message)
                    ActionResult(
                        success = callResult.success,
                        action = "CALL_CONTACT",
                        message = callResult.message
                    )
                }
                "ANSWER_QUESTION" -> {
                    val query = (intent.parameters["query"] as? String) ?: intent.raw_text
                    val res = toolRegistry.knowledgeProvider.answerQuestion(query)
                    lastAssistantResult = res
                    com.alone.brain.response.ConversationContext.instance.recordResult(res)
                    ActionResult(
                        success = res.isSuccess,
                        action = "ANSWER_QUESTION",
                        message = res.voiceExplanation
                    )
                }
                "MCP_TOOL" -> {
                    val toolName = intent.target ?: ""
                    val output = kotlinx.coroutines.runBlocking {
                        com.alone.brain.mcp.McpToolRouter.instance.routeAndExecute(toolName, intent.parameters)
                    }
                    ActionResult(
                        success = true,
                        action = "MCP_TOOL",
                        message = output
                    )
                }
                "YOUTUBE_SEARCH", "DEVICE_INFO", "STORAGE_INFO", "RAM_INFO",
                "LIST_APPLICATIONS",
                "OPEN_SETTINGS", "OPEN_WIFI", "OPEN_BLUETOOTH", "OPEN_BATTERY_SETTINGS" -> {
                    val actResult = kotlinx.coroutines.runBlocking {
                        intentRouter.route(intent)
                    }
                    if (intent.intent == "LIST_APPLICATIONS") {
                        val type = (intent.parameters["type"] as? String) ?: intent.target ?: "all"
                        val card = com.alone.assistant.results.AssistantResult(
                            type = com.alone.assistant.results.ResultType.WEBPAGE_OR_SUMMARY,
                            title = "${type.replaceFirstChar { it.uppercase() }} Applications",
                            summary = actResult.message,
                            source = "Android System",
                            voiceExplanation = actResult.message
                        )
                        lastAssistantResult = card
                        com.alone.brain.response.ConversationContext.instance.recordResult(card)
                    } else if (intent.intent in listOf("DEVICE_INFO", "STORAGE_INFO", "RAM_INFO")) {
                        val card = com.alone.assistant.results.AssistantResult(
                            type = com.alone.assistant.results.ResultType.WEBPAGE_OR_SUMMARY,
                            title = "Device Information",
                            summary = actResult.message,
                            source = "Android System",
                            voiceExplanation = actResult.message
                        )
                        lastAssistantResult = card
                        com.alone.brain.response.ConversationContext.instance.recordResult(card)
                    }
                    actResult
                }
                else -> {
                    val query = intent.raw_text.ifBlank { intent.target ?: "General question" }
                    val res = toolRegistry.knowledgeProvider.answerQuestion(query)
                    lastAssistantResult = res
                    com.alone.brain.response.ConversationContext.instance.recordResult(res)
                    ActionResult(
                        success = res.isSuccess,
                        action = "ANSWER_QUESTION",
                        message = res.voiceExplanation
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during execution of ${intent.intent}: ${e.message}")
            ActionResult(
                success = false,
                action = intent.intent,
                message = "Execution error: ${e.message}"
            )
        }
    }
}
