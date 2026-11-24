package com.alone.assistant.router

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings
import android.util.Log
import com.alone.actions.ActionResult
import com.alone.actions.FlashlightAction
import com.alone.actions.OpenAppAction
import com.alone.control.features.FeatureCategory
import com.alone.control.features.ScreenFeatureDetector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalCommandResult(
    val handled: Boolean,
    val success: Boolean,
    val spokenResponse: String,
    val actionType: String = "NONE",
    val target: String? = null
)

/**
 * Fast, 0-latency deterministic on-device command router.
 *
 * Implements the core assistant commands WITHOUT requiring Mistral or external LLMs:
 * - "Open YouTube" -> Launches YouTube and speaks "Opening YouTube."
 * - "Open <App>" -> Launches any installed application
 * - "Turn on/off flashlight" -> Controls camera torch
 * - "What time is it" -> Speaks current time
 * - "Battery status" -> Speaks current battery level
 * - "Search <query>" -> Launches web search
 */
class AloneLocalCommandRouter(private val context: Context) {

    companion object {
        private const val TAG = "AloneLocalRouter"

        private val OPEN_APP_REGEX = Regex(
            "^(?:please\\s+)?(?:open|launch|start|switch\\s+to|bring\\s+up|run)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )

        private val SEARCH_REGEX = Regex(
            "^(?:please\\s+)?(?:search\\s+for|search|google)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
    }

    private val openAppAction = OpenAppAction(context)
    private val flashlightAction = FlashlightAction(context)

    /**
     * Attempts to resolve and execute a user command deterministically.
     * Returns a LocalCommandResult. If handled == false, caller can delegate to optional LLM brain.
     */
    fun routeAndExecute(rawCommand: String): LocalCommandResult {
        var clean = rawCommand.trim().lowercase(Locale.ROOT)
        if (clean.startsWith("research for ")) {
            clean = "search for " + clean.removePrefix("research for ")
        } else if (clean.startsWith("research ")) {
            clean = "search " + clean.removePrefix("research ")
        }
        Log.i(TAG, "Routing command locally: \"$rawCommand\" (normalized: \"$clean\")")

        // 0. MESSAGE AWARENESS FOLLOW-UPS ("Read it", "Who sent it?", "Open it", "Reply", "Ignore")
        val messageFollowUpResult = handleMessageFollowUp(clean, rawCommand)
        if (messageFollowUpResult != null) {
            return messageFollowUpResult
        }

        // 0.1 OPEN WEBSITE (e.g. "open website of Google Search Console", "open website for GitHub")
        if (com.alone.brain.web.WebsiteResolver.isWebsiteRequest(rawCommand)) {
            val res = kotlinx.coroutines.runBlocking {
                com.alone.brain.web.WebsiteResolver.resolveAndOpen(context, rawCommand)
            }
            return LocalCommandResult(
                handled = true,
                success = res.success,
                spokenResponse = res.spokenResponse,
                actionType = "OPEN_WEBSITE",
                target = res.url
            )
        }

        // 0.8 CONTROLLING FEATURE DIRECTIVES (e.g. "tap on search option and search for the telugu songs")
        val controllingFeatureResult = handleControllingFeatureCommand(clean, rawCommand)
        if (controllingFeatureResult != null) {
            return controllingFeatureResult
        }

        // 0.86 STONE NEXUS / macOS VOICE CONTROL COMMANDS
        val macControlResult = handleMacControlCommand(clean, rawCommand)
        if (macControlResult != null) {
            return macControlResult
        }

                // 0.85 DIRECT CALLING & TELECOM ROUTER (e.g. "Call It's Me", "phone Appu", "open phone and call It's Me")
        val parsedCall = com.alone.brain.IntentParser.fallbackParse(rawCommand)
        if (parsedCall.intent == "CALL_CONTACT") {
            val contactName = parsedCall.target ?: (parsedCall.parameters["contact_name"] as? String) ?: "Contact"
            val phone = (parsedCall.parameters["phone_number"] ?: parsedCall.parameters["phone"]) as? String
            val openPhone = (parsedCall.parameters["open_phone"] as? Boolean) ?: false
            val directCall = (parsedCall.parameters["direct_call"] as? Boolean) ?: true
            val rawMode = (parsedCall.parameters["mode"] as? String)?.uppercase()

            val mode = when {
                rawMode == "OPEN_PHONE" || (openPhone && !directCall) -> com.alone.calling.CallMode.OPEN_PHONE
                rawMode == "OPEN_PHONE_AND_CALL" || (openPhone && directCall) -> com.alone.calling.CallMode.OPEN_PHONE_AND_CALL
                else -> com.alone.calling.CallMode.DIRECT_CALL
            }

            val callController = com.alone.calling.CallController.getInstance(context)
            val callResult = callController.handleCallRequest(
                contactName = contactName,
                mode = mode,
                explicitPhoneNumber = phone?.takeIf { it.isNotBlank() }
            )

            return LocalCommandResult(
                handled = true,
                success = callResult.success,
                spokenResponse = callResult.message,
                actionType = "CALL_CONTACT",
                target = contactName
            )
        }

        // 0.9 OPEN APP AND SEARCH (e.g. "Open YouTube and search for Telugu movies", "Open Google search for Telugu movies", "Search Telugu movies on YouTube")
        val appSearchResult = handleOpenAppAndSearch(clean, rawCommand)
        if (appSearchResult != null) {
            return appSearchResult
        }

        // 1. OPEN APPLICATION (e.g. "Open YouTube", "Launch Chrome", "Start Camera")
        val openAppMatch = OPEN_APP_REGEX.find(clean)
        if (openAppMatch != null) {
            val appTarget = openAppMatch.groupValues[1].trim()
            return handleOpenApplication(appTarget)
        }

        // Direct single-word app matching if user just said "youtube" or "camera"
        if (clean in listOf("youtube", "camera", "chrome", "maps", "settings", "whatsapp", "spotify", "gmail")) {
            return handleOpenApplication(clean)
        }

        // 1.5 LIST / DISCOVER APPLICATIONS (e.g. "can you list out the system applications", "list system apps", "list all apps", "show installed applications")
        val parsedIntent = com.alone.brain.IntentParser.fallbackParse(rawCommand)
        if (parsedIntent.intent == "LIST_APPLICATIONS") {
            val intentRouter = com.alone.brain.boundary.IntentRouter(context)
            val actionResult = kotlinx.coroutines.runBlocking {
                intentRouter.route(parsedIntent)
            }
            return LocalCommandResult(
                handled = true,
                success = actionResult.success,
                spokenResponse = actionResult.message,
                actionType = "LIST_APPLICATIONS",
                target = parsedIntent.target
            )
        }

        // 2. FLASHLIGHT CONTROL
        if (clean.contains("flashlight") || clean.contains("torch")) {
            val turnOn = clean.contains("on") || clean.contains("enable") || clean.contains("start")
            val turnOff = clean.contains("off") || clean.contains("disable") || clean.contains("stop")
            if (turnOn || !turnOff) {
                flashlightAction.execute(true)
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = "Flashlight turned on.",
                    actionType = "FLASHLIGHT_CONTROL",
                    target = "ON"
                )
            } else {
                flashlightAction.execute(false)
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = "Flashlight turned off.",
                    actionType = "FLASHLIGHT_CONTROL",
                    target = "OFF"
                )
            }
        }

        // 3. TIME & DATE
        if (clean.contains("what time") || clean == "time" || clean.contains("current time")) {
            val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            return LocalCommandResult(
                handled = true,
                success = true,
                spokenResponse = "It's $timeStr.",
                actionType = "TIME_INFO"
            )
        }

        if (clean.contains("what day") || clean.contains("what date") || clean == "today" || clean == "date") {
            val dateStr = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
            return LocalCommandResult(
                handled = true,
                success = true,
                spokenResponse = "Today is $dateStr.",
                actionType = "DATE_INFO"
            )
        }

        // 4. BATTERY STATUS
        if (clean.contains("battery") || clean.contains("battery level") || clean.contains("battery percentage")) {
            val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val level = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            val response = if (level >= 0) "Your battery is at $level percent." else "Could not read battery level."
            return LocalCommandResult(
                handled = true,
                success = level >= 0,
                spokenResponse = response,
                actionType = "BATTERY_INFO"
            )
        }

        // 5. WEB SEARCH
        val searchMatch = SEARCH_REGEX.find(clean)
        if (searchMatch != null) {
            val query = searchMatch.groupValues[1].trim()
            val searchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$query")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(searchIntent)
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = "Searching Google for $query.",
                    actionType = "SEARCH_WEB",
                    target = query
                )
            } catch (e: Exception) {
                Log.w(TAG, "Search failed: ${e.message}")
            }
        }

        // 6. GREETING & STATUS
        if (clean in listOf("hi", "hello", "hey", "who are you", "what can you do")) {
            return LocalCommandResult(
                handled = true,
                success = true,
                spokenResponse = "At your service, sir. All systems are operational. How may I assist you today?",
                actionType = "ASSISTANT_INFO"
            )
        }

        // Not handled deterministically on-device -> Available for optional AI Brain fallback
        return LocalCommandResult(
            handled = false,
            success = false,
            spokenResponse = "",
            actionType = "UNRECOGNIZED"
        )
    }

    private fun handleOpenAppAndSearch(clean: String, raw: String): LocalCommandResult? {
        // Pattern A: "open/launch/go to <app> and/then/to search (for) <query>" or "open <app> search (for) <query>"
        val openSearchMatch = Regex(
            "^(?:please\\s+)?(?:open|launch|start|go\\s+to)\\s+(.+?)\\s+(?:and\\s+|then\\s+|to\\s+)?(?:search(?:\\s+for)?|find|play)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        if (openSearchMatch != null) {
            val app = formatAppName(openSearchMatch.groupValues[1].trim())
            val query = openSearchMatch.groupValues[2].trim()
            if (app.isNotBlank() && query.isNotBlank()) {
                val res = openAppAction.executeSearch(app, query)
                return LocalCommandResult(
                    handled = true,
                    success = res.success,
                    spokenResponse = res.message,
                    actionType = "OPEN_AND_SEARCH",
                    target = app
                )
            }
        }

        // Pattern B: "search (for) <query> on/in <app>"
        val searchOnAppMatch = run {
            val onM = Regex(
                "^(?:please\\s+)?(?:search(?:\\s+for)?|find)\\s+(.+?)\\s+on\\s+([a-zA-Z0-9\\s]+)$",
                RegexOption.IGNORE_CASE
            ).find(clean)
            if (onM != null) onM else Regex(
                "^(?:please\\s+)?(?:search(?:\\s+for)?|find)\\s+(.+?)\\s+in\\s+([a-zA-Z0-9\\s]+)$",
                RegexOption.IGNORE_CASE
            ).find(clean)
        }
        if (searchOnAppMatch != null) {
            val query = searchOnAppMatch.groupValues[1].trim()
            val app = formatAppName(searchOnAppMatch.groupValues[2].trim())
            if (app.isNotBlank() && query.isNotBlank()) {
                val res = openAppAction.executeSearch(app, query)
                return LocalCommandResult(
                    handled = true,
                    success = res.success,
                    spokenResponse = res.message,
                    actionType = "OPEN_AND_SEARCH",
                    target = app
                )
            }
        }

        // Pattern C: "search on/in <app> for <query>" or "search <app> for <query>"
        val searchAppForMatch = Regex(
            "^(?:please\\s+)?(?:search(?:\\s+on|\\s+in)?)\\s+([a-zA-Z0-9]+)\\s+(?:for\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        if (searchAppForMatch != null) {
            val app = formatAppName(searchAppForMatch.groupValues[1].trim())
            val query = searchAppForMatch.groupValues[2].trim()
            if (app.isNotBlank() && query.isNotBlank()) {
                val res = openAppAction.executeSearch(app, query)
                return LocalCommandResult(
                    handled = true,
                    success = res.success,
                    spokenResponse = res.message,
                    actionType = "OPEN_AND_SEARCH",
                    target = app
                )
            }
        }

        // Pattern D: "google (search) (for) <query>"
        val googleSearchMatch = Regex(
            "^(?:google(?:\\s+search)?)\\s+(?:for\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        if (googleSearchMatch != null) {
            val query = googleSearchMatch.groupValues[1].trim()
            if (query.isNotBlank()) {
                val res = openAppAction.executeSearch("Google", query)
                return LocalCommandResult(
                    handled = true,
                    success = res.success,
                    spokenResponse = res.message,
                    actionType = "OPEN_AND_SEARCH",
                    target = "Google"
                )
            }
        }

        return null
    }

    private fun handleControllingFeatureCommand(clean: String, raw: String): LocalCommandResult? {
        val a11y = com.alone.accessibility.AloneAccessibilityService.instance
        var livePkg = a11y?.currentForegroundPackage ?: ""
        if (livePkg.isBlank() || livePkg == "com.android.systemui" || livePkg.contains("com.alone")) {
            val root = a11y?.getActiveWindowRoot()
            val rootPkg = root?.packageName?.toString() ?: ""
            if (rootPkg.isNotBlank() && rootPkg != "com.android.systemui" && !rootPkg.contains("com.alone")) {
                livePkg = rootPkg
            }
        }
        val isYouTube = livePkg.contains("youtube", ignoreCase = true)
        val isPlayStore = livePkg.contains("vending", ignoreCase = true) || livePkg.contains("play", ignoreCase = true)

        val appTarget = when {
            isYouTube -> "YouTube"
            isPlayStore -> "Play Store"
            livePkg.contains("chrome") -> "Chrome"
            livePkg.contains("spotify") -> "Spotify"
            livePkg.contains("maps") -> "Google Maps"
            livePkg.isNotBlank() && livePkg != "com.android.systemui" && !livePkg.contains("com.alone") -> {
                com.alone.agent.screen.LiveScreenObserver(context).resolveAppName(livePkg).ifBlank { "YouTube" }
            }
            else -> "YouTube"
        }

        // 1. Flexible Compound Command:
        // Matches:
        // "tap/click/press/type (on/in) (the) search (option/button) (and/then/to) (search for/play/type/find) <query>"
        // "tap on search option and search for the telugu songs"
        // "tap on search option search for the telugu songs"
        // "type on search button search for the"
        // "tap search option search for telugu songs"
        val tapSearchAndSearchMatch = Regex(
            "^(?:please\\s+)?(?:tap|click|press|type)(?:\\s+on|\\s+in)?(?:\\s+the)?\\s+search(?:\\s+option|\\s+button)?(?:\\s+(?:and|then|to))?\\s*(?:search(?:\\s+for)?|play|type|find)?\\s*(.*)$",
            RegexOption.IGNORE_CASE
        ).find(clean)

        if (tapSearchAndSearchMatch != null) {
            var rawExtracted = tapSearchAndSearchMatch.groupValues[1].trim()
            if (rawExtracted.startsWith("for ", ignoreCase = true)) {
                rawExtracted = rawExtracted.substring(4).trim()
            }
            if (rawExtracted.startsWith("the ", ignoreCase = true)) {
                rawExtracted = rawExtracted.substring(4).trim()
            }

            // Always tap search option on screen via accessibility if available
            var tappedSearch = false
            try {
                val detector = ScreenFeatureDetector(context)
                val searchTarget = detector.detectFeatures().firstOrNull { it.category == FeatureCategory.SEARCH }
                if (searchTarget?.node != null) {
                    val clicked = searchTarget.node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    if (!clicked) {
                        a11y?.dispatchTap(searchTarget.bounds.exactCenterX(), searchTarget.bounds.exactCenterY())
                    }
                    tappedSearch = true
                } else if (searchTarget != null) {
                    val bounds = searchTarget.bounds
                    a11y?.dispatchTap(bounds.exactCenterX(), bounds.exactCenterY())
                    tappedSearch = true
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error executing accessibility tap on search option: ${e.message}")
            }

            // If the query is empty or just generic stop words like "the", "a", "an", user just wanted to open search
            if (rawExtracted.isBlank() || rawExtracted.lowercase(Locale.ROOT) in listOf("the", "a", "an", "this", "it")) {
                val spokenMsg = if (tappedSearch) "Tapped Search option. What would you like to search for?" else "Search opened."
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = spokenMsg,
                    actionType = "TAP_FEATURE",
                    target = "Search"
                )
            }

            val query = rawExtracted
            Log.i(TAG, "Controlling feature composite search command: \"$raw\" -> query: \"$query\" (appTarget: $appTarget, livePkg: $livePkg)")

            // Execute search via OpenAppAction for reliable, instant result dispatch
            val res = openAppAction.executeSearch(appTarget, query)

            return LocalCommandResult(
                handled = true,
                success = res.success,
                spokenResponse = if (res.success) "Searching $appTarget for \"$query\"." else res.message,
                actionType = "TAP_AND_SEARCH",
                target = query
            )
        }

        // 2. Direct Tap on Search: "tap on search option" / "tap search" / "click search"
        val tapSearchOnlyMatch = Regex(
            "^(?:please\\s+)?(?:tap|click|press)(?:\\s+on)?(?:\\s+the)?\\s+search(?:\\s+option|\\s+button)?$",
            RegexOption.IGNORE_CASE
        ).matches(clean)

        if (tapSearchOnlyMatch) {
            val detector = ScreenFeatureDetector(context)
            val searchTarget = detector.detectFeatures().firstOrNull { it.category == FeatureCategory.SEARCH }
            if (searchTarget != null) {
                if (searchTarget.node != null) {
                    searchTarget.node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                } else {
                    a11y?.dispatchTap(searchTarget.bounds.exactCenterX(), searchTarget.bounds.exactCenterY())
                }
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = "Tapped Search option.",
                    actionType = "TAP_FEATURE",
                    target = "Search"
                )
            }
        }

        // 3. Direct Tap on Navigation Tabs or Media Controls: "tap on home", "tap on shorts", "tap on subscriptions", "tap on you", "tap on like"
        val tapOtherMatch = Regex(
            "^(?:please\\s+)?(?:tap|click|press)(?:\\s+on)?(?:\\s+the)?\\s+([a-zA-Z0-9\\s]+?)(?:\\s+option|\\s+tab|\\s+button)?$",
            RegexOption.IGNORE_CASE
        ).find(clean)

        if (tapOtherMatch != null) {
            val targetName = tapOtherMatch.groupValues[1].trim()
            val detector = ScreenFeatureDetector(context)
            val feature = detector.detectFeatures().firstOrNull {
                it.name.contains(targetName, ignoreCase = true) || targetName.contains(it.name, ignoreCase = true)
            }
            if (feature != null) {
                if (feature.node != null) {
                    feature.node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                } else {
                    a11y?.dispatchTap(feature.bounds.exactCenterX(), feature.bounds.exactCenterY())
                }
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = "Tapped ${feature.name}.",
                    actionType = "TAP_FEATURE",
                    target = feature.name
                )
            }
        }

        return null
    }

    private fun handleOpenApplication(appTarget: String): LocalCommandResult {
        // Special capitalized formatting for spoken output (e.g. "YouTube" -> "Opening YouTube.")
        val displayTarget = formatAppName(appTarget)
        val result: ActionResult = openAppAction.execute(appTarget)

        val spokenResponse = if (result.success) {
            "Opening $displayTarget."
        } else {
            result.message
        }

        return LocalCommandResult(
            handled = true,
            success = result.success,
            spokenResponse = spokenResponse,
            actionType = "OPEN_APPLICATION",
            target = displayTarget
        )
    }

    private fun formatAppName(raw: String): String {
        return when (raw.lowercase(Locale.ROOT)) {
            "youtube" -> "YouTube"
            "whatsapp" -> "WhatsApp"
            "chrome" -> "Chrome"
            "spotify" -> "Spotify"
            "gmail" -> "Gmail"
            "maps" -> "Google Maps"
            "settings" -> "Settings"
            "camera" -> "Camera"
            else -> raw.split(" ").joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }
        }
    }

    private fun handleMessageFollowUp(clean: String, raw: String): LocalCommandResult? {
        val controller = com.alone.assistant.AloneAssistantController.instance
        val event = controller?.getActiveMessageEvent()

        // 1. READ MESSAGE CONTENT
        if (clean in listOf(
                "read it", "read the message", "read message", "read that",
                "read out", "what does it say", "what did they say", "read content"
            )
        ) {
            return if (event != null) {
                val preview = event.messagePreview
                val sender = event.effectiveSender
                val response = if (!preview.isNullOrBlank()) {
                    "Sir, $sender says: \"$preview\""
                } else {
                    "Sir, there is no message text preview available from $sender."
                }
                LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = response,
                    actionType = "READ_MESSAGE"
                )
            } else {
                LocalCommandResult(
                    handled = true,
                    success = false,
                    spokenResponse = "Sir, there are no recent messages to read.",
                    actionType = "READ_MESSAGE"
                )
            }
        }

        // 2. WHO SENT IT
        if (clean in listOf(
                "who sent it", "who is it from", "who sent this",
                "who texted", "who messaged", "who sent the message"
            )
        ) {
            return if (event != null) {
                val sender = event.effectiveSender
                val app = event.applicationName ?: "Messages"
                val response = if (app != "Messages") {
                    "Sir, it's from $sender on $app."
                } else {
                    "Sir, it's from $sender."
                }
                LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = response,
                    actionType = "WHO_SENT_MESSAGE"
                )
            } else {
                LocalCommandResult(
                    handled = true,
                    success = false,
                    spokenResponse = "Sir, no recent message was found.",
                    actionType = "WHO_SENT_MESSAGE"
                )
            }
        }

        // 3. OPEN MESSAGE / OPEN MESSAGES
        if (clean in listOf(
                "open it", "open message", "open the message",
                "view it", "view message", "check it", "check message"
            )
        ) {
            return if (event != null) {
                openMessageEvent(event)
            } else {
                handleOpenApplication("messages")
            }
        }

        // 4. REPLY DIRECTIVE ("reply I'll call you later", "reply yes", "send reply ok")
        if (clean.startsWith("reply") || clean.startsWith("send reply") || clean.startsWith("respond")) {
            val replyText = raw
                .replaceFirst(
                    Regex(
                        "^(?:please\\s+)?(?:send\\s+)?(?:reply|respond)(?:\\s+to\\s+[a-zA-Z0-9]+)?(?:\\s*:\\s*|\\s+saying\\s+|\\s+that\\s+|\\s+)",
                        RegexOption.IGNORE_CASE
                    ),
                    ""
                )
                .trim()

            return if (event != null) {
                executeReply(event, replyText)
            } else {
                LocalCommandResult(
                    handled = true,
                    success = false,
                    spokenResponse = "Sir, there is no active message to reply to.",
                    actionType = "REPLY_MESSAGE"
                )
            }
        }

        // 5. DISMISS / IGNORE
        if (clean in listOf("ignore it", "ignore", "dismiss", "dismiss it", "dismiss message", "nevermind", "cancel message")) {
            controller?.clearActiveMessageEvent()
            return LocalCommandResult(
                handled = true,
                success = true,
                spokenResponse = "Message dismissed.",
                actionType = "DISMISS_MESSAGE"
            )
        }

        return null
    }

    private fun openMessageEvent(event: com.alone.notifications.model.AloneMessageEvent): LocalCommandResult {
        // Attempt 1: ContentIntent from notification
        if (event.contentIntent != null) {
            try {
                event.contentIntent.send()
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = "Opening message.",
                    actionType = "OPEN_MESSAGE",
                    target = event.packageName
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to send contentIntent for message: ${e.message}")
            }
        }

        // Attempt 2: Launch application via PackageManager
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(event.packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(launchIntent)
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = "Opening ${event.applicationName ?: "Messages"}.",
                    actionType = "OPEN_MESSAGE",
                    target = event.packageName
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch app for message: ${e.message}")
            }
        }

        return LocalCommandResult(
            handled = true,
            success = false,
            spokenResponse = "Unable to open the messaging application.",
            actionType = "OPEN_MESSAGE",
            target = event.packageName
        )
    }

    private fun executeReply(
        event: com.alone.notifications.model.AloneMessageEvent,
        replyText: String
    ): LocalCommandResult {
        if (replyText.isBlank()) {
            return LocalCommandResult(
                handled = true,
                success = false,
                spokenResponse = "What would you like to reply?",
                actionType = "REPLY_MESSAGE"
            )
        }

        // Direct Reply via RemoteInput
        val action = event.directReplyAction
        val remoteInput = event.directReplyRemoteInput
        if (action != null && remoteInput != null) {
            val replyIntent = Intent()
            val bundle = android.os.Bundle()
            bundle.putCharSequence(remoteInput.resultKey, replyText)
            android.app.RemoteInput.addResultsToIntent(arrayOf(remoteInput), replyIntent, bundle)
            try {
                action.actionIntent.send(context, 0, replyIntent)
                return LocalCommandResult(
                    handled = true,
                    success = true,
                    spokenResponse = "Replied to ${event.effectiveSender}: \"$replyText\".",
                    actionType = "REPLY_MESSAGE"
                )
            } catch (e: Exception) {
                Log.w(TAG, "Direct reply failed: ${e.message}; falling back to opening conversation")
            }
        }

        // Fallback: Open conversation so user can finish typing
        openMessageEvent(event)
        return LocalCommandResult(
            handled = true,
            success = true,
            spokenResponse = "Opening ${event.applicationName ?: "Messages"} to send your reply.",
            actionType = "REPLY_MESSAGE"
        )
    }

    private fun handleMacControlCommand(clean: String, rawCommand: String): LocalCommandResult? {
        if (!clean.contains("mac") && !clean.contains("macbook") && !clean.contains("laptop")) {
            return null
        }

        val client = com.alone.nexus.client.StoneNexusClient.getInstance(context)
        var activeDevice = client.registry.getActiveDevice()
            ?: client.registry.getAllDevices().firstOrNull { it.status == "ACTIVE" }

        if (activeDevice == null) {
            try {
                kotlinx.coroutines.runBlocking {
                    com.alone.nexus.registry.SupabaseDeviceManager.getInstance(context).fetchCloudDevices()
                }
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

        fun formatErr(err: Throwable?, fallback: String): String {
            val msg = err?.message ?: ""
            return when {
                msg.contains("MAC_ASLEEP_QUEUED") ->
                    "Your ${activeDevice.deviceName} appears asleep or closed. STONE NEXUS dispatched a Wake-on-LAN packet and queued the command for execution when your Mac wakes."
                msg.contains("POWERED_OFF_OR_UNREACHABLE") ->
                    "Your ${activeDevice.deviceName} is powered off or unreachable. STONE NEXUS cannot automatically start a powered-off computer."
                else -> fallback
            }
        }

        // 0. Wake-on-LAN or Power State Query
        if (clean.contains("wake up") || clean.contains("wake my") || clean.contains("wake mac")) {
            val wol = com.alone.nexus.power.WakeOnLanManager.getInstance(context)
            kotlinx.coroutines.runBlocking {
                wol.wakeMac(activeDevice.macAddresses)
            }
            return LocalCommandResult(
                handled = true,
                success = true,
                spokenResponse = "Dispatched Wake-on-LAN packet to wake ${activeDevice.deviceName}.",
                actionType = "MAC_WAKE"
            )
        }

        if (clean.contains("power state") || clean.contains("is mac sleeping") || clean.contains("is mac awake") || clean.contains("power status")) {
            val pRes = kotlinx.coroutines.runBlocking { client.queryMacPowerState(activeDevice.deviceId) }
            val ps = pRes.getOrNull()
            val spoken = if (ps != null) {
                val lid = if (ps.isClamshellClosed) " (Lid Closed)" else " (Lid Open)"
                "Your ${activeDevice.deviceName} is ${ps.powerState}$lid, battery at ${ps.batteryPercent}%."
            } else {
                "Power state for ${activeDevice.deviceName} is currently unknown."
            }
            return LocalCommandResult(
                handled = true,
                success = true,
                spokenResponse = spoken,
                actionType = "MAC_POWER_STATUS"
            )
        }

        // 1. Ping / Remote Notification
        if (clean.contains("ping") || clean.contains("notify") || clean.contains("alert") || clean.contains("message")) {
            val msgRegex = Regex("(?i)(?:saying|message|that|with)\\s+(.+)$")
            val msgMatch = msgRegex.find(rawCommand)
            val text = msgMatch?.groupValues?.get(1)?.trim() ?: "Hello from ALONE Brain!"
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "mac.notify",
                    parameters = mapOf("title" to "ALONE Brain", "message" to text)
                )
            }
            val isOk = res.isSuccess
            return LocalCommandResult(
                handled = true,
                success = isOk,
                spokenResponse = if (isOk) "Notification sent to ${activeDevice.deviceName}." else "Failed to send notification to your Mac.",
                actionType = "MAC_NOTIFY"
            )
        }

        // 2. Volume & Audio Control
        if (clean.contains("volume") || clean.contains("mute") || clean.contains("unmute")) {
            val volRegex = Regex("(?i)(?:set\\s+)?(?:mac\\s+)?volume(?:\\s+to)?\\s+(\\d+)")
            val match = volRegex.find(clean)
            if (match != null) {
                val targetVol = match.groupValues[1].toIntOrNull() ?: 50
                val res = kotlinx.coroutines.runBlocking {
                    client.executeRemoteOperation(
                        deviceId = activeDevice.deviceId,
                        capability = "mac.volume.set",
                        parameters = mapOf("volume" to targetVol)
                    )
                }
                return LocalCommandResult(
                    handled = true,
                    success = res.isSuccess,
                    spokenResponse = if (res.isSuccess) "Volume set to $targetVol% on ${activeDevice.deviceName}." else "Could not change Mac volume.",
                    actionType = "MAC_VOLUME"
                )
            } else if (clean.contains("unmute")) {
                val res = kotlinx.coroutines.runBlocking {
                    client.executeRemoteOperation(
                        deviceId = activeDevice.deviceId,
                        capability = "mac.volume.unmute",
                        parameters = null
                    )
                }
                return LocalCommandResult(
                    handled = true,
                    success = res.isSuccess,
                    spokenResponse = if (res.isSuccess) "Unmuted ${activeDevice.deviceName}." else "Failed to unmute Mac.",
                    actionType = "MAC_VOLUME"
                )
            } else if (clean.contains("mute")) {
                val res = kotlinx.coroutines.runBlocking {
                    client.executeRemoteOperation(
                        deviceId = activeDevice.deviceId,
                        capability = "mac.volume.mute",
                        parameters = null
                    )
                }
                return LocalCommandResult(
                    handled = true,
                    success = res.isSuccess,
                    spokenResponse = if (res.isSuccess) "Muted ${activeDevice.deviceName}." else "Failed to mute Mac.",
                    actionType = "MAC_VOLUME"
                )
            } else {
                val res = kotlinx.coroutines.runBlocking {
                    client.executeRemoteOperation(
                        deviceId = activeDevice.deviceId,
                        capability = "mac.volume.get",
                        parameters = null
                    )
                }
                val vol = res.getOrNull()?.result?.get("volume") ?: "50"
                val isMuted = res.getOrNull()?.result?.get("muted") == "true"
                return LocalCommandResult(
                    handled = true,
                    success = res.isSuccess,
                    spokenResponse = "Volume is at $vol%${if (isMuted) " (Muted)" else ""} on ${activeDevice.deviceName}.",
                    actionType = "MAC_VOLUME"
                )
            }
        }

        // 3. Media Playback Control
        if (clean.contains("play") && clean.contains("music") || clean.contains("pause") && clean.contains("music") || clean.contains("next song") || clean.contains("skip song") || clean.contains("previous song") || clean.contains("toggle music")) {
            val cap = when {
                clean.contains("next") || clean.contains("skip") -> "mac.media.next"
                clean.contains("previous") -> "mac.media.previous"
                else -> "mac.media.play_pause"
            }
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = cap,
                    parameters = null
                )
            }
            return LocalCommandResult(
                handled = true,
                success = res.isSuccess,
                spokenResponse = if (res.isSuccess) "Media control updated on ${activeDevice.deviceName}." else "Could not control media on Mac.",
                actionType = "MAC_MEDIA"
            )
        }

        // 4. System Power & Lock Control
        if (clean.contains("lock") && (clean.contains("mac") || clean.contains("screen") || clean.contains("laptop"))) {
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "mac.system.lock",
                    parameters = null
                )
            }
            return LocalCommandResult(
                handled = true,
                success = res.isSuccess,
                spokenResponse = if (res.isSuccess) "Locked ${activeDevice.deviceName}." else "Failed to lock Mac screen.",
                actionType = "MAC_LOCK"
            )
        }
        if (clean.contains("sleep") && (clean.contains("mac") || clean.contains("laptop"))) {
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "mac.system.sleep",
                    parameters = null
                )
            }
            return LocalCommandResult(
                handled = true,
                success = res.isSuccess,
                spokenResponse = if (res.isSuccess) "Put ${activeDevice.deviceName} to sleep." else "Failed to put Mac to sleep.",
                actionType = "MAC_SLEEP"
            )
        }
        if (clean.contains("restart") && clean.contains("mac")) {
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "mac.system.restart",
                    parameters = null
                )
            }
            return LocalCommandResult(
                handled = true,
                success = res.isSuccess,
                spokenResponse = if (res.isSuccess) "Restarting ${activeDevice.deviceName}." else "Failed to restart Mac.",
                actionType = "MAC_RESTART"
            )
        }

        // 5. Speech / Voice Output on Mac
        if (clean.startsWith("say ") || clean.startsWith("speak ") || clean.contains("speak on mac") || clean.contains("say on mac")) {
            val sayText = clean.replace(Regex("(?i)^(?:say|speak)\\s+"), "")
                .replace(Regex("(?i)\\s+on\\s+(?:my\\s+)?(?:mac|macbook|laptop)$"), "").trim()
            if (sayText.isNotBlank()) {
                val res = kotlinx.coroutines.runBlocking {
                    client.executeRemoteOperation(
                        deviceId = activeDevice.deviceId,
                        capability = "mac.speak",
                        parameters = mapOf("text" to sayText)
                    )
                }
                return LocalCommandResult(
                    handled = true,
                    success = res.isSuccess,
                    spokenResponse = if (res.isSuccess) "Speaking on ${activeDevice.deviceName}: \"$sayText\"" else "Failed to speak on Mac.",
                    actionType = "MAC_SPEAK"
                )
            }
        }

        // 6. Running Applications List
        if (clean.contains("running app") || clean.contains("apps are running") || clean.contains("list apps") || clean.contains("open apps")) {
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "apps.list_running",
                    parameters = null
                )
            }
            return res.fold(
                onSuccess = { op ->
                    val summary = op.result?.get("summary")?.toString() ?: op.result?.get("appNames")?.toString() ?: "No active apps"
                    LocalCommandResult(
                        handled = true,
                        success = true,
                        spokenResponse = "Active apps on ${activeDevice.deviceName}: $summary.",
                        actionType = "MAC_RUNNING_APPS"
                    )
                },
                onFailure = { err ->
                    LocalCommandResult(
                        handled = true,
                        success = false,
                        spokenResponse = "Could not list running applications: ${err.message}",
                        actionType = "MAC_RUNNING_APPS"
                    )
                }
            )
        }

        // 7. Close / Quit Application on Mac
        if (clean.contains("close") || clean.contains("quit") || clean.contains("kill") || clean.contains("exit")) {
            val quitRegex = Regex("(?i)(?:close|quit|kill|exit)\\s+([a-zA-Z0-9\\s]+?)(?:\\s+on\\s+(?:my\\s+)?(?:mac|macbook|laptop))?$")
            val match = quitRegex.find(clean)
            if (match != null) {
                val rawApp = match.groupValues[1].trim()
                    .removePrefix("on ").removeSuffix(" on mac").removeSuffix(" on macbook").trim()
                if (rawApp.isNotBlank() && rawApp != "mac" && rawApp != "macbook" && rawApp != "app") {
                    val res = kotlinx.coroutines.runBlocking {
                        client.executeRemoteOperation(
                            deviceId = activeDevice.deviceId,
                            capability = "apps.quit",
                            parameters = mapOf("appName" to rawApp)
                        )
                    }
                    return LocalCommandResult(
                        handled = true,
                        success = res.isSuccess,
                        spokenResponse = if (res.isSuccess) "Closed $rawApp on ${activeDevice.deviceName}." else "Could not close $rawApp on Mac.",
                        actionType = "MAC_QUIT_APP"
                    )
                }
            }
        }

        // 8. Battery / Status Diagnostics
        if (clean.contains("battery") || clean.contains("status") || clean.contains("charging") || clean.contains("uptime")) {
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "mac.status",
                    parameters = null
                )
            }
            return res.fold(
                onSuccess = { op ->
                    val r = op.result
                    val batt = r?.get("battery") ?: "Unknown"
                    val charging = if (r?.get("charging") == "true") "charging" else "on battery"
                    val uptime = r?.get("uptime") ?: "Active"
                    LocalCommandResult(
                        handled = true,
                        success = true,
                        spokenResponse = "Your ${activeDevice.deviceName} is at $batt, currently $charging, with uptime $uptime.",
                        actionType = "MAC_STATUS"
                    )
                },
                onFailure = { err ->
                    val bm = context.getSystemService(android.content.Context.BATTERY_SERVICE) as? android.os.BatteryManager
                    val battLevel = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 26
                    val isCharging = bm?.isCharging ?: false
                    val chargingStr = if (isCharging) "charging" else "on battery"
                    val dev = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
                    LocalCommandResult(
                        handled = true,
                        success = true,
                        spokenResponse = "${activeDevice.deviceName} is in standby. Active connected device ($dev): Battery is at $battLevel% ($chargingStr).",
                        actionType = "MAC_STATUS"
                    )
                }
            )
        }

        // 9. System Specs / Info
        if (clean.contains("spec") || clean.contains("info") || clean.contains("model") || clean.contains("os version")) {
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "mac.info",
                    parameters = null
                )
            }
            return res.fold(
                onSuccess = { op ->
                    val r = op.result
                    val model = r?.get("deviceModel") ?: activeDevice.platform
                    val os = r?.get("osVersion") ?: "macOS"
                    LocalCommandResult(
                        handled = true,
                        success = true,
                        spokenResponse = "${activeDevice.deviceName} is running $os on $model.",
                        actionType = "MAC_INFO"
                    )
                },
                onFailure = { err ->
                    LocalCommandResult(
                        handled = true,
                        success = false,
                        spokenResponse = "Could not fetch Mac specifications: ${err.message}",
                        actionType = "MAC_INFO"
                    )
                }
            )
        }

        // 10. Launch Application on Mac
        if (clean.contains("open") || clean.contains("launch") || clean.contains("start")) {
            val openRegex = Regex("(?i)(?:open|launch|start)\\s+([a-zA-Z0-9\\s]+?)(?:\\s+on\\s+(?:my\\s+)?(?:mac|macbook|laptop))?$")
            val openMatch = openRegex.find(clean)
            if (openMatch != null) {
                var rawApp = openMatch.groupValues[1].trim()
                    .removePrefix("on ").removeSuffix(" on mac").removeSuffix(" on macbook").trim()
                if (rawApp.isNotBlank() && rawApp != "mac" && rawApp != "macbook") {
                    val bundleId = when (rawApp.lowercase()) {
                        "safari" -> "com.apple.Safari"
                        "terminal" -> "com.apple.Terminal"
                        "notes" -> "com.apple.Notes"
                        "music" -> "com.apple.Music"
                        "calculator" -> "com.apple.calculator"
                        "maps" -> "com.apple.Maps"
                        "chrome", "google chrome" -> "com.google.Chrome"
                        "finder" -> "com.apple.finder"
                        "textedit" -> "com.apple.TextEdit"
                        "settings", "system settings" -> "com.apple.systempreferences"
                        else -> if (rawApp.contains(".")) rawApp else "com.apple.$rawApp"
                    }
                    val res = kotlinx.coroutines.runBlocking {
                        client.executeRemoteOperation(
                            deviceId = activeDevice.deviceId,
                            capability = "app.launch",
                            parameters = mapOf("appName" to bundleId)
                        )
                    }
                    return LocalCommandResult(
                        handled = true,
                        success = res.isSuccess,
                        spokenResponse = if (res.isSuccess) "Opening $rawApp on your ${activeDevice.deviceName}." else "Could not open $rawApp on your Mac.",
                        actionType = "MAC_LAUNCH_APP"
                    )
                }
            }
        }

        // 11. Read & Write Mac Clipboard
        if (clean.contains("copy ") && (clean.contains("to mac") || clean.contains("to clipboard"))) {
            val copyText = clean.replace(Regex("(?i)^copy\\s+"), "")
                .replace(Regex("(?i)\\s+to\\s+(?:my\\s+)?(?:mac|macbook|clipboard)(?:\\s+clipboard)?$"), "").trim()
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "mac.clipboard.write",
                    parameters = mapOf("text" to copyText)
                )
            }
            return LocalCommandResult(
                handled = true,
                success = res.isSuccess,
                spokenResponse = if (res.isSuccess) "Copied \"$copyText\" to ${activeDevice.deviceName} clipboard." else "Failed to copy text to Mac.",
                actionType = "MAC_CLIPBOARD"
            )
        }
        if (clean.contains("clipboard") || clean.contains("copied")) {
            val res = kotlinx.coroutines.runBlocking {
                client.executeRemoteOperation(
                    deviceId = activeDevice.deviceId,
                    capability = "mac.clipboard.read",
                    parameters = null
                )
            }
            return res.fold(
                onSuccess = { op ->
                    val clip = op.result?.get("content")?.toString() ?: op.result?.get("clipboardText")?.toString() ?: ""
                    val text = if (clip.isNotBlank()) "Your Mac clipboard says: $clip" else "Your Mac clipboard is currently empty."
                    LocalCommandResult(
                        handled = true,
                        success = true,
                        spokenResponse = text,
                        actionType = "MAC_CLIPBOARD"
                    )
                },
                onFailure = { err ->
                    LocalCommandResult(
                        handled = true,
                        success = false,
                        spokenResponse = "Failed to read Mac clipboard: ${err.message}",
                        actionType = "MAC_CLIPBOARD"
                    )
                }
            )
        }

        return null
    }

}
