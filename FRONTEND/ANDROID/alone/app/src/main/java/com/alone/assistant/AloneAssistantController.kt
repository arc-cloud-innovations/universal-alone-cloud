package com.alone.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.alone.actions.AloneToolExecutor
import com.alone.actions.ToolExecutorInterface
import com.alone.assistant.router.AloneLocalCommandRouter
import com.alone.brain.*
import com.alone.speech.AloneSpeechManager
import com.alone.speech.AloneTtsManager
import com.alone.speech.TtsManagerInterface
import com.alone.ui.visualizer.AloneLiquidVisualizerController
import com.alone.wakeword.AloneWakeWordManager
import com.alone.voice.SpeechPriority
import com.alone.voice.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.alone.assistant.results.AssistantResult

/**
 * Central Orchestrator & State Machine for the ALONE System Voice Assistant.
 *
 * Coordinates:
 * - System VoiceInteractionService entry point
 * - System-level Natural Voice Manager (English, Telugu, Mixed)
 * - Local "Hey ALONE" Hotword detection
 * - On-demand Speech recognition (never continuous)
 * - Mistral AI Brain planning and conversation
 * - Controlled Android Tool execution & verification
 * - Screen Context observation
 * - Audio state management & microphone lifecycle
 * - Living Liquid Intelligence visualizer
 */
class AloneAssistantController(
    private val context: Context,
    var brain: Brain = AloneMistralBrain(),
    var toolExecutor: ToolExecutorInterface = AloneToolExecutor(context),
    var ttsManager: TtsManagerInterface = AloneTtsManager(context)
) {
    val voiceManager by lazy { VoiceManager.getInstance(context) }

    companion object {
        private const val TAG = "AloneController"

        @Volatile
        var instance: AloneAssistantController? = null
            private set

        fun getOrCreate(context: Context): AloneAssistantController {
            return instance ?: synchronized(this) {
                instance ?: AloneAssistantController(context.applicationContext).also { instance = it }
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Subsystem Managers
    val audioStateManager = AloneAudioStateManager()
    val roleManager = AloneAssistantRoleManager(context)
    val screenContextManager = AloneScreenContextManager()
    val visualizerController = AloneLiquidVisualizerController()
    val wakeWordManager = AloneWakeWordManager(context)
    val localCommandRouter = AloneLocalCommandRouter(context)
    val toolRegistry = com.alone.brain.tools.AloneToolRegistry.getOrCreate(context)
    val agentLoop = com.alone.brain.agent.AloneAgentLoop(
        context = context,
        toolRegistry = toolRegistry
    )
    val naturalLanguageEngine by lazy { com.alone.naturallanguage.NaturalLanguageEngine() }
    val agentOrchestrator by lazy { com.alone.agent.AgentOrchestrator(context) }
    val naturalInteractionEngine by lazy {
        com.alone.naturallanguage.NaturalInteractionEngine(
            context = context,
            agentOrchestrator = agentOrchestrator
        )
    }
    val voiceSession by lazy {
        com.alone.voice.VoiceSession(
            com.alone.voice.WhisperEngine(context),
            com.alone.voice.TextToSpeechEngine(context)
        )
    }
    var isBackgroundWakeWordEnabled: Boolean = false  // Wake-word disabled by default; OS native activation is primary
    var isTtsEnabled: Boolean = true

    /**
     * User-controlled microphone toggle.
     * When false the microphone MUST NOT open under any circumstance.
     * Set to true only via an explicit user action (mic button tap, system assist gesture).
     */
    @Volatile
    var isMicUserEnabled: Boolean = false
        private set

    fun enableMicForOneCommand() {
        isMicUserEnabled = true
    }

    fun disableMic() {
        isMicUserEnabled = false
        speechManager?.stopListening()
        audioStateManager.transitionTo(AudioMode.IDLE_MODE)
    }

    private var speechManager: AloneSpeechManager? = null

    // State & Listeners
    var currentState: AssistantState = AssistantState.STANDBY
        private set

    var commandTimeoutMs: Long = 6500L
    var isConversationModeEnabled: Boolean = true
    var conversationFollowUpTimeoutMs: Long = 5000L

    private val eventListeners = mutableListOf<(AssistantEvent) -> Unit>()
    private var dismissTimerRunnable: Runnable? = null
    private var commandTimeoutRunnable: Runnable? = null

    init {
        setupWakeWordListener()
        setupPowerButtonListener()
        (brain as? AloneMistralBrain)?.agentLoop = agentLoop
        scope.launch {
            try {
                com.alone.voice.VoiceSettingsRepository(context).voiceSettingsFlow.collect { voiceSettings ->
                    isTtsEnabled = voiceSettings.voiceEnabled
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error observing voiceSettings: ${e.message}")
            }
        }
    }

    fun addEventListener(listener: (AssistantEvent) -> Unit) {
        eventListeners.add(listener)
    }

    fun removeEventListener(listener: (AssistantEvent) -> Unit) {
        eventListeners.remove(listener)
    }

    private fun postEvent(event: AssistantEvent) {
        mainHandler.post {
            for (listener in eventListeners) {
                try {
                    listener(event)
                } catch (e: Exception) {
                    Log.w(TAG, "Error in event listener: ${e.message}")
                }
            }
        }
    }

    private fun setState(state: AssistantState) {
        currentState = state
        visualizerController.transitionState(state)
    }

    // ==========================================
    // 1. SYSTEM INITIALIZATION & WAKE WORD
    // ==========================================

    private fun setupWakeWordListener() {
        wakeWordManager.addWakeWordListener { keyword ->
            Log.i(TAG, "Wake word trigger received from manager: $keyword")
            handleWakeWordDetected(keyword)
        }
    }

    fun onSystemAssistantReady() {
        Log.i(TAG, "[ALONE-PIPELINE] 2. System Assistant Ready (Native OS Activation is primary)")
        setState(AssistantState.STANDBY)
        postEvent(AssistantEvent.SystemReady)

        // Sync with AloneWakePrivacyManager and AloneWakeManager
        try {
            val privacyManager = com.alone.integrations.voice.wake.AloneWakePrivacyManager(context)
            val isWakeAllowed = privacyManager.privacyState.value.isWakeEnabled

            if (isWakeAllowed || isBackgroundWakeWordEnabled) {
                Log.i(TAG, "Starting ALONE Production Wake Detection subsystem...")
                audioStateManager.transitionTo(AudioMode.WAKE_WORD_MODE)
                com.alone.integrations.voice.wake.AloneWakeManager.getInstance(context).start()
            } else {
                Log.i(TAG, "Wake-word disabled in privacy settings. ALONE activates via Android system assistant gesture/intent.")
                audioStateManager.transitionTo(AudioMode.IDLE_MODE)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error starting wake manager on system ready: ${e.message}")
        }
    }

    fun onSystemAssistantShutdown() {
        Log.i(TAG, "ALONE VoiceInteractionService is shutting down. Releasing resources...")
        try {
            com.alone.integrations.voice.wake.AloneWakeManager.getInstance(context).stop()
        } catch (_: Exception) {}
        wakeWordManager.stop()
        speechManager?.stopListening()
        speechManager?.release()
        speechManager = null
        ttsManager.stop()
        audioStateManager.transitionTo(AudioMode.IDLE_MODE)
        setState(AssistantState.DISABLED)
    }

    private fun handleWakeWordDetected(keyword: String) {
        cancelInactivityTimer()
        cancelCommandTimeout()

        // Instant audio feedback chime
        AloneSoundFeedback.playActivationChime()

        // Wake-word detector already pauses mic upon detection in triggerWakeWord(), but enforce here as well
        Log.i(TAG, "[ALONE-PIPELINE] 5. STOP/PAUSE wake listener (audio mode transitioning to LISTENING_MODE)")
        wakeWordManager.pause()
        audioStateManager.transitionTo(AudioMode.LISTENING_MODE)
        setState(AssistantState.AWAKE)
        postEvent(AssistantEvent.WakeWordDetected(keyword))

        // Open ALONE VoiceInteractionSession
        Log.i(TAG, "[ALONE-PIPELINE] 6. Open ALONE VoiceInteractionSession")
        val sessionOpened = AloneVoiceInteractionService.showAssistantSession()

        if (!sessionOpened) {
            Log.d(TAG, "VoiceInteractionService not bound as system assistant; opening liquid animation & speech recognition directly.")
            startVoiceInteractionFlow()
        } else {
            // Watchdog fallback: if system onShow() is delayed, ensure speech flow still proceeds
            mainHandler.postDelayed({
                if (currentState == AssistantState.AWAKE || currentState == AssistantState.WAKE_DETECTED) {
                    Log.d(TAG, "Session onShow watchdog triggered; advancing to liquid animation & speech recognition.")
                    startVoiceInteractionFlow()
                }
            }, 400L)
        }
    }

    /**
     * Start command capture on-demand (e.g. from Android Assist gesture / power button, Wake Word, or Orb tap).
     *
     * Flow:
     * 1. ASSISTANT_ACTIVATED -> Liquid wave entrance animation
     * 2. Read screen & identify foreground application (e.g., YouTube)
     * 3. Announce contextual greeting ("I see you're on YouTube! How can I help you?")
     * 4. Seamlessly activate command listening for user speech
     */
    fun startVoiceInteractionFlow() {
        if (currentState == AssistantState.ACTIVATING || currentState == AssistantState.LISTENING ||
            currentState == AssistantState.ASSISTANT_ACTIVATED) {
            Log.d(TAG, "Voice interaction flow already active ($currentState), skipping duplicate invocation.")
            return
        }
        cancelInactivityTimer()
        cancelCommandTimeout()
        clearActiveMessageEvent()
        wakeWordManager.pause()
        ttsManager.stop()

        // Gate on user mic toggle
        enableMicForOneCommand()

        setState(AssistantState.ASSISTANT_ACTIVATED)
        postEvent(AssistantEvent.ActivationStarted)

        // Screen Awareness & Active Application Identification
        val a11y = com.alone.accessibility.AloneAccessibilityService.instance
        val activeRoot = a11y?.getActiveWindowRoot() ?: a11y?.rootInActiveWindow
        val livePkg = a11y?.currentForegroundPackage?.ifBlank { null }
            ?: activeRoot?.packageName?.toString() ?: ""

        val liveObserver = com.alone.agent.screen.LiveScreenObserver(context)
        val appName = if (livePkg.isNotBlank() && !livePkg.contains("com.alone")) {
            liveObserver.resolveAppName(livePkg)
        } else {
            ""
        }

        // Check if on YouTube or specific screen state
        val isYouTube = livePkg.contains("youtube", ignoreCase = true) || appName.equals("YouTube", ignoreCase = true)
        val screenState = if (isYouTube || appName.isNotBlank()) liveObserver.captureLiveScreen(forceRefresh = true) else null

        val greetingText = when {
            isYouTube && (screenState?.screenTitle?.contains("Shorts", ignoreCase = true) == true ||
                    screenState?.elements?.any { it.text?.contains("Shorts", ignoreCase = true) == true } == true) -> {
                "I see you're watching YouTube Shorts! How can I help you?"
            }
            isYouTube -> {
                "I see you're on YouTube! How can I help you?"
            }
            appName.isNotBlank() && appName != "System" && appName != "Current App" -> {
                "I see you're using $appName! How can I help you?"
            }
            else -> {
                "How can I help you?"
            }
        }

        Log.i(TAG, "[ALONE-PIPELINE] Screen identified app: '$appName' ($livePkg). Greeting: '$greetingText'")

        // Detect Controlling Features of the active app and blast liquid wave into anchored droplets
        val detector = com.alone.control.features.ScreenFeatureDetector(context)
        val controllingFeatures = detector.detectFeatures()
        if (controllingFeatures.isNotEmpty()) {
            Log.i(TAG, "[ALONE-PIPELINE] Controlling features identified (${controllingFeatures.size}). Blasting liquid wave into droplets.")
            postEvent(AssistantEvent.ControllingFeaturesIdentified(controllingFeatures))
        }

        // Attach dynamic page navigation listener to morph droplets when moving between pages
        ensurePageChangeListenerAttached()

        // Display the greeting on the liquid card / UI immediately
        postEvent(AssistantEvent.ResponseStarted(greetingText))

        // If TTS is stopped from ALONE side, seamlessly transition to command listening without vocal interruption
        if (!isTtsEnabled) {
            Log.i(TAG, "[ALONE-PIPELINE] TTS stopped from ALONE side: Skipping vocal greeting and activating command listening immediately.")
            postEvent(AssistantEvent.ResponseCompleted)
            activateCommandListening(isFollowUp = false)
            return
        }

        // Speak the greeting, then transition seamlessly to command listening
        setState(AssistantState.RESPONDING)
        audioStateManager.transitionTo(AudioMode.TTS_MODE)

        var listeningStarted = false
        val triggerListeningOnce = {
            if (!listeningStarted) {
                listeningStarted = true
                mainHandler.post {
                    activateCommandListening(isFollowUp = false)
                }
            }
        }

        voiceManager.speak(
            text = greetingText,
            priority = SpeechPriority.USER_INTERACTION,
            onAudioEnergy = { energy ->
                visualizerController.onAudioEnergy(energy, isTts = true)
                postEvent(AssistantEvent.AudioLevelChanged(energy, isTts = true))
            },
            onComplete = {
                postEvent(AssistantEvent.ResponseCompleted)
                triggerListeningOnce()
            }
        )

        // Safety fallback: Ensure listening activates even if TTS completes early or takes long
        mainHandler.postDelayed({
            triggerListeningOnce()
        }, 2800L)
    }

    private var pageChangeListenerAttached = false
    private val pageChangeObserver: (String, String) -> Unit = { pkg, cls ->
        if (currentState != AssistantState.STANDBY && currentState != AssistantState.DISABLED) {
            scope.launch {
                val detector = com.alone.control.features.ScreenFeatureDetector(context)
                val newFeatures = detector.detectFeatures()
                if (newFeatures.isNotEmpty()) {
                    Log.i(TAG, "[ALONE-PIPELINE] Page moved in app ($pkg / $cls). Gliding blasted droplets to ${newFeatures.size} new features.")
                    postEvent(AssistantEvent.PageNavigated(newFeatures))
                }
            }
        }
    }

    private fun ensurePageChangeListenerAttached() {
        if (pageChangeListenerAttached) return
        val a11y = com.alone.accessibility.AloneAccessibilityService.instance ?: return
        pageChangeListenerAttached = true
        a11y.addPageChangeListener(pageChangeObserver)
    }

    /**
     * Active message event currently associated with an announcement or follow-up conversation.
     */
    @Volatile
    var hasActiveResultCard: Boolean = false
    private var activeMessageEvent: com.alone.notifications.model.AloneMessageEvent? = null

    fun getActiveMessageEvent(): com.alone.notifications.model.AloneMessageEvent? = activeMessageEvent

    fun setActiveMessageEvent(event: com.alone.notifications.model.AloneMessageEvent?) {
        activeMessageEvent = event
    }

    fun clearActiveMessageEvent() {
        activeMessageEvent = null
    }

    val hasActiveMessageEvent: Boolean get() = activeMessageEvent != null

    fun stopNotificationInforming() {
        mainHandler.post {
            Log.i(TAG, "stopNotificationInforming: Immediately halting voice, speech recognizer, and overlay.")
            clearActiveMessageEvent()
            voiceManager.stop()
            ttsManager.stop()
            speechManager?.stopListening()
            audioStateManager.transitionTo(AudioMode.IDLE_MODE)
            com.alone.assistant.AloneNonDisturbingWaveOverlay.dismiss()
            dismissSession(force = true)
        }
    }

    private val powerButtonReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            val action = intent?.action ?: return
            if (action == android.content.Intent.ACTION_SCREEN_OFF || action == android.content.Intent.ACTION_SCREEN_ON) {
                if (hasActiveMessageEvent || voiceManager.isSpeaking() || currentState == AssistantState.SPEAKING || currentState == AssistantState.LISTENING) {
                    Log.i(TAG, "Power button event ($action) detected -> stopping informing immediately.")
                    stopNotificationInforming()
                }
            }
        }
    }

    private fun setupPowerButtonListener() {
        try {
            val filter = android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_SCREEN_OFF)
                addAction(android.content.Intent.ACTION_SCREEN_ON)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(powerButtonReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(powerButtonReceiver, filter)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register power button receiver in controller: ${e.message}")
        }
    }

    /**
     * Announces an incoming background message via TTS, animates liquid visualizer,
     * and automatically exits the screen cleanly after informing the notification details to the user.
     */
    fun announceMessageThenListen(
        announcementText: String,
        event: com.alone.notifications.model.AloneMessageEvent? = null,
        enableFollowUpListening: Boolean = false,
        autoExitAfterAnnouncement: Boolean = true
    ) {
        if (event != null) {
            setActiveMessageEvent(event)
        }
        cancelInactivityTimer()
        cancelCommandTimeout()
        wakeWordManager.pause()
        ttsManager.stop()

        // Do not open microphone during notification announcements
        if (enableFollowUpListening) {
            enableMicForOneCommand()
        } else {
            disableMic()
        }

        setState(AssistantState.ASSISTANT_ACTIVATED)
        postEvent(AssistantEvent.ActivationStarted)
        postEvent(AssistantEvent.ResponseStarted(announcementText))

        mainHandler.postDelayed({
            setState(AssistantState.RESPONDING)
            audioStateManager.transitionTo(AudioMode.TTS_MODE)

            val isTelugu = announcementText.any { com.alone.speech.ResponseLanguageDetector.isTeluguChar(it) }

            val cleanSpeech = com.alone.notifications.engine.MessageAnnouncementFormatter.cleanContentText(announcementText)
                .ifBlank {
                    if (isTelugu) {
                        "సర్, మీకు కొత్త మెసేజ్ వచ్చింది."
                    } else {
                        "Sir, you have a new message."
                    }
                }

            val targetLang = when {
                cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isTeluguChar(it) } -> {
                    if (cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isLatinChar(it) }) {
                        com.alone.voice.VoiceLanguage.MIXED
                    } else {
                        com.alone.voice.VoiceLanguage.TELUGU
                    }
                }
                cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isDevanagariChar(it) } -> com.alone.voice.VoiceLanguage.HINDI
                cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isTamilChar(it) } -> com.alone.voice.VoiceLanguage.TAMIL
                cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isKannadaChar(it) } -> com.alone.voice.VoiceLanguage.KANNADA
                cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isMalayalamChar(it) } -> com.alone.voice.VoiceLanguage.MALAYALAM
                else -> null
            }

            voiceManager.speak(
                text = cleanSpeech,
                explicitLanguage = targetLang,
                priority = SpeechPriority.NOTIFICATION,
                onAudioEnergy = { energy ->
                    visualizerController.onAudioEnergy(energy, isTts = true)
                    postEvent(AssistantEvent.AudioLevelChanged(energy, isTts = true))
                },
                onComplete = {
                    postEvent(AssistantEvent.ResponseCompleted)

                    if (enableFollowUpListening && getActiveMessageEvent() != null) {
                        val activeEv = getActiveMessageEvent()!!
                        val askQuestion = when {
                            isTelugu -> "ఈ మెసేజ్‌ని ఓపెన్ చేయమంటారా?"
                            cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isDevanagariChar(it) } -> "क्या मैं यह मैसेज खोलूँ?"
                            else -> "Can I open this message for you, sir?"
                        }
                        val askLang = when {
                            isTelugu -> com.alone.voice.VoiceLanguage.TELUGU
                            cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isDevanagariChar(it) } -> com.alone.voice.VoiceLanguage.HINDI
                            else -> com.alone.voice.VoiceLanguage.ENGLISH
                        }

                        val subtitleGuide = when {
                            isTelugu -> "ఓపెన్ చేయమంటారా? (Yes / No)"
                            cleanSpeech.any { com.alone.speech.ResponseLanguageDetector.isDevanagariChar(it) } -> "खोलूँ? (Yes / No)"
                            else -> "Can I open this message? (Yes / No)"
                        }
                        com.alone.assistant.AloneNonDisturbingWaveOverlay.updateSubtitle(subtitleGuide)

                        mainHandler.postDelayed({
                            voiceManager.speak(
                                text = askQuestion,
                                explicitLanguage = askLang,
                                priority = SpeechPriority.NOTIFICATION,
                                onAudioEnergy = { e ->
                                    visualizerController.onAudioEnergy(e, isTts = true)
                                    postEvent(AssistantEvent.AudioLevelChanged(e, isTts = true))
                                },
                                onComplete = {
                                    Log.i(TAG, "Notification open prompt finished -> Opening microphone for user response.")
                                    enableMicForOneCommand()
                                    activateCommandListening(isFollowUp = true)
                                }
                            )
                        }, 180L)
                    } else if (autoExitAfterAnnouncement) {
                        Log.i(TAG, "Notification details informed to user -> Exiting screen automatically.")
                        mainHandler.postDelayed({
                            dismissSession()
                        }, 750L)
                    } else {
                        finishInteractionCycle()
                    }
                }
            )

            // Watchdog fallback
            val estimatedSpeechMs = (cleanSpeech.length * 150L + 16000L).coerceIn(12000L, 30000L)
            val watchdog = Runnable {
                if (currentState == AssistantState.RESPONDING && getActiveMessageEvent() != null) {
                    Log.i(TAG, "Notification announcement watchdog triggered -> Exiting screen.")
                    dismissSession()
                }
            }
            dismissTimerRunnable = watchdog
            mainHandler.postDelayed(watchdog, estimatedSpeechMs)
        }, 120L)
    }



    /**
     * Turns on the command microphone for ONE user command.
     */
    fun activateCommandListening(isFollowUp: Boolean = false) {
        // Never open the mic if the user has not explicitly enabled it
        if (!isMicUserEnabled) {
            Log.i(TAG, "activateCommandListening skipped — mic not enabled by user.")
            return
        }
        voiceManager.stop()
        ttsManager.stop()
        cancelInactivityTimer()
        cancelCommandTimeout()
        audioStateManager.transitionTo(AudioMode.LISTENING_MODE)
        setState(AssistantState.LISTENING)
        postEvent(AssistantEvent.ListeningStarted)

        Log.i(TAG, "[ALONE-PIPELINE] 8. Start normal speech recognition (listening for ${if (isFollowUp) "follow-up command" else "command"})")

        val timeoutMs = if (isFollowUp) conversationFollowUpTimeoutMs else commandTimeoutMs
        val timeoutRunnable = Runnable {
            if (currentState == AssistantState.LISTENING) {
                Log.i(TAG, "[ALONE-PIPELINE] Command listening timeout reached (${timeoutMs}ms) with no speech detected -> returning to STANDBY")
                speechManager?.stopListening()
                postEvent(AssistantEvent.Timeout)
                setState(AssistantState.TIMEOUT)
                finishInteractionCycle(autoDismissDelayMs = 1200L)
            }
        }
        commandTimeoutRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, timeoutMs)

        if (speechManager == null) {
            speechManager = AloneSpeechManager(
                context = context,
                onPartialText = { partial ->
                    cancelCommandTimeout()
                    postEvent(AssistantEvent.PartialSpeech(partial))
                },
                onFinalText = { command ->
                    cancelCommandTimeout()
                    onUserCommandCaptured(command)
                },
                onRmsChanged = { rms ->
                    visualizerController.onAudioEnergy(rms, isTts = false)
                    postEvent(AssistantEvent.AudioLevelChanged(rms, isTts = false))
                },
                onError = { err ->
                    cancelCommandTimeout()
                    onSpeechError(err)
                }
            )
        }

        speechManager?.startListening()
    }

    private fun cancelCommandTimeout() {
        commandTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        commandTimeoutRunnable = null
    }

    // ==========================================
    // 2. NOTIFICATION INTERACTION & COMMAND PROCESSING
    // ==========================================

    fun openMessageEvent(event: com.alone.notifications.model.AloneMessageEvent) {
        var launched = false
        try {
            if (event.contentIntent != null) {
                event.contentIntent.send()
                launched = true
                Log.i(TAG, "Successfully triggered contentIntent for ${event.packageName}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "contentIntent send failed: ${e.message}")
        }

        if (!launched) {
            try {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(event.packageName)?.apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                if (launchIntent != null) {
                    context.startActivity(launchIntent)
                    launched = true
                    Log.i(TAG, "Successfully launched application package ${event.packageName}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch package ${event.packageName}: ${e.message}")
            }
        }
    }

    private fun handleNotificationFollowUpCommand(
        command: String,
        event: com.alone.notifications.model.AloneMessageEvent
    ) {
        speechManager?.stopListening()
        cancelCommandTimeout()
        clearActiveMessageEvent()

        val cleanCommand = com.alone.speech.AloneSpeechManager.stripWakePhrase(command)
        val lower = cleanCommand.lowercase().trim()

        val isTelugu = command.any { com.alone.speech.ResponseLanguageDetector.isTeluguChar(it) } ||
                event.messagePreview?.any { com.alone.speech.ResponseLanguageDetector.isTeluguChar(it) } == true
        val isHindi = command.any { com.alone.speech.ResponseLanguageDetector.isDevanagariChar(it) }

        val appName = event.applicationName ?: "Messages"

        val isOpen = lower.contains("open") ||
                lower.contains("yes") ||
                lower.contains("sure") ||
                lower.contains("yeah") ||
                lower.contains("yep") ||
                lower.contains("ok") ||
                lower.contains("please") ||
                lower.contains("ఓపెన్") ||
                lower.contains("అవును") ||
                lower.contains("సరే") ||
                lower.contains("తెరవండి") ||
                lower.contains("చెయ్") ||
                lower.contains("చేయి") ||
                lower.contains("खोलो") ||
                lower.contains("हाँ")

        val isCancel = lower.contains("no") ||
                lower.contains("stop") ||
                lower.contains("don't") ||
                lower.contains("cancel") ||
                lower.contains("leave") ||
                lower.contains("dismiss") ||
                lower.contains("never") ||
                lower.contains("close") ||
                lower.contains("వద్దు") ||
                lower.contains("లేదు") ||
                lower.contains("ఆపు") ||
                lower.contains("కాదు") ||
                lower.contains("క్లోజ్") ||
                lower.contains("नहीं") ||
                lower.contains("मत") ||
                lower.contains("रहने दो")

        when {
            isOpen -> {
                Log.i(TAG, "User said OPEN for notification from ${event.packageName}.")
                com.alone.assistant.AloneNonDisturbingWaveOverlay.updateSubtitle(
                    if (isTelugu) "ఓపెన్ చేస్తున్నాను..." else "Opening $appName..."
                )

                val confirmText = when {
                    isTelugu -> "ఓపెన్ చేస్తున్నాను సర్."
                    isHindi -> "खोल रहा हूँ सर।"
                    else -> "Opening $appName, sir."
                }
                val confirmLang = when {
                    isTelugu -> com.alone.voice.VoiceLanguage.TELUGU
                    isHindi -> com.alone.voice.VoiceLanguage.HINDI
                    else -> com.alone.voice.VoiceLanguage.ENGLISH
                }

                voiceManager.speak(
                    text = confirmText,
                    explicitLanguage = confirmLang,
                    priority = SpeechPriority.NOTIFICATION,
                    onComplete = {
                        openMessageEvent(event)
                        mainHandler.postDelayed({
                            dismissSession(force = true)
                        }, 500L)
                    }
                )
            }

            isCancel -> {
                Log.i(TAG, "User declined to open message.")
                val cancelText = when {
                    isTelugu -> "సరే సర్."
                    isHindi -> "ठीक है सर।"
                    else -> "Okay, sir."
                }
                val cancelLang = when {
                    isTelugu -> com.alone.voice.VoiceLanguage.TELUGU
                    isHindi -> com.alone.voice.VoiceLanguage.HINDI
                    else -> com.alone.voice.VoiceLanguage.ENGLISH
                }

                voiceManager.speak(
                    text = cancelText,
                    explicitLanguage = cancelLang,
                    priority = SpeechPriority.NOTIFICATION,
                    onComplete = {
                        dismissSession(force = true)
                    }
                )
            }

            else -> {
                Log.i(TAG, "User gave non-binary command during follow up: '$cleanCommand'")
                audioStateManager.transitionTo(AudioMode.THINKING_MODE)
                onUserCommandCaptured(command)
            }
        }
    }

    fun processUserCommand(command: String) {
        val currentEvent = activeMessageEvent
        if (currentEvent != null) {
            handleNotificationFollowUpCommand(command, currentEvent)
            return
        }
        onUserCommandCaptured(command)
    }

    private fun onUserCommandCaptured(command: String) {
        val currentEvent = activeMessageEvent
        if (currentEvent != null) {
            handleNotificationFollowUpCommand(command, currentEvent)
            return
        }
        // Crucial: Turn OFF microphone immediately once command is captured
        speechManager?.stopListening()
        audioStateManager.transitionTo(AudioMode.THINKING_MODE)

        val cleanCommand = AloneSpeechManager.stripWakePhrase(command)

        if (cleanCommand.isBlank() ||
            cleanCommand.equals("alone", ignoreCase = true) ||
            cleanCommand.equals("hey alone", ignoreCase = true)
        ) {
            Log.d(TAG, "Empty or wake phrase captured, resuming command listening directly.")
            activateCommandListening(isFollowUp = false)
            return
        }

        val lower = cleanCommand.lowercase().trim()

        // Immediate Interruption / Cancellation
        if (lower in listOf("stop", "cancel", "shut up", "be quiet", "silence", "ఆపు", "ఆపండి")) {
            voiceManager.stop()
            ttsManager.stop()
            speakResponse("Okay, sir.")
            return
        }

        // Bilingual Language Preference Controls
        if (lower in listOf("speak in telugu", "switch to telugu", "talk in telugu", "speak telugu", "తెలుగులో మాట్లాడు", "తెలుగులో చెప్పు")) {
            voiceManager.setLanguagePreference("TELUGU")
            speakResponse("ఖచ్చితంగా సర్. ఇకనుండి నేను తెలుగులో మాట్లాడతాను.")
            return
        }

        if (lower in listOf("speak in english", "switch to english", "talk in english", "speak english", "ఇంగ్లీష్ లో మాట్లాడు")) {
            voiceManager.setLanguagePreference("ENGLISH")
            speakResponse("Sure, sir. I will speak in English from now on.")
            return
        }

        if (lower in listOf("speak mixed", "speak in english and telugu", "speak in telugu and english", "talk in mixed")) {
            voiceManager.setLanguagePreference("MIXED")
            speakResponse("Sure sir. నేను English మరియు Telugu రెండింటిలో మాట్లాడతాను.")
            return
        }

        if (lower in listOf("auto language", "auto detect language", "detect language automatically")) {
            voiceManager.setLanguagePreference("AUTO")
            speakResponse("Automatic language detection is now active, sir.")
            return
        }

        if (lower in listOf("speak in hindi", "switch to hindi", "talk in hindi", "speak hindi", "हिंदी में बात करो", "हिंदी में बोलो")) {
            voiceManager.setLanguagePreference("HINDI")
            speakResponse("ज़रूर सर, अब से मैं हिंदी में बात करूँगा।")
            return
        }

        if (lower in listOf("speak in tamil", "switch to tamil", "talk in tamil", "speak tamil", "தமிழில் பேசு")) {
            voiceManager.setLanguagePreference("TAMIL")
            speakResponse("நிச்சயமாக சார். இனி நான் தமிழில் பேசுவேன்.")
            return
        }

        if (lower in listOf("speak in kannada", "switch to kannada", "talk in kannada", "speak kannada", "ಕನ್ನಡದಲ್ಲಿ ಮಾತನಾಡು")) {
            voiceManager.setLanguagePreference("KANNADA")
            speakResponse("ಖಂಡಿತ ಸರ್. ಇನ್ನು ಮುಂದೆ ನಾನು ಕನ್ನಡದಲ್ಲಿ ಮಾತನಾಡುತ್ತೇನೆ.")
            return
        }

        if (lower in listOf("speak in malayalam", "switch to malayalam", "talk in malayalam", "speak malayalam", "മലയാളത്തിൽ സംസാരിക്കൂ")) {
            voiceManager.setLanguagePreference("MALAYALAM")
            speakResponse("തീർച്ചയായും സാർ. ഇനി മുതൽ ഞാൻ മലയാളത്തിൽ സംസാരിക്കും.")
            return
        }

        setState(AssistantState.PROCESSING)
        postEvent(AssistantEvent.UserCommand(cleanCommand))

        // ========================================================================
        // 0. ACCESSIBILITY PERMISSION CONFIRMATION HANDLER
        // Checks if user is responding to "Say 'Move on' to continue" for AccessibilityService
        // ========================================================================
        val a11yStateManager = com.alone.accessibility.AccessibilityStateManager.getInstance(context)
        if (a11yStateManager.isWaitingForConfirmation()) {
            val decision = a11yStateManager.evaluateVoiceConfirmation(cleanCommand)
            when (decision) {
                com.alone.accessibility.VoiceConfirmationResult.CONFIRMED -> {
                    a11yStateManager.onUserConfirmed(context)
                    speakResponse("Opening Accessibility settings. Please enable ALONE to continue.")
                    dismissSession()
                    return
                }
                com.alone.accessibility.VoiceConfirmationResult.CANCELLED -> {
                    a11yStateManager.onUserCancelled()
                    com.alone.control.task.TaskResumeManager.getInstance(context).clearPendingTask()
                    speakResponse("Understood. I cancelled the task.")
                    dismissSession()
                    return
                }
                com.alone.accessibility.VoiceConfirmationResult.AMBIGUOUS -> {
                    speakResponse(com.alone.accessibility.AccessibilityStateManager.PROMPT_CONFIRMATION_UNCLEAR)
                    return
                }
            }
        }

        // ========================================================================
        // 0.1 CONFIRMATION HANDLER: Check if user is responding to a pending HIGH-risk prompt
        // ========================================================================
        if (agentLoop.confirmationManager.hasPendingConfirmation) {
            if (lower in listOf("yes", "proceed", "confirm", "sure", "do it", "go ahead", "okay", "ok", "yes please")) {
                scope.launch {
                    val res = agentLoop.confirmationManager.executeConfirmed()
                    speakResponse(res.voiceSummary ?: res.output)
                }
                return
            } else if (lower in listOf("no", "cancel", "stop", "don't", "abort", "no thanks")) {
                val cancelMsg = agentLoop.confirmationManager.cancelPending()
                speakResponse(cancelMsg)
                return
            }
        }

        // ========================================================================
        // 0.5 LOCAL DETERMINISTIC & CONTROLLING FEATURE COMMAND ROUTER
        // ========================================================================
        val localResult = localCommandRouter.routeAndExecute(cleanCommand)
        if (localResult.handled) {
            Log.i(TAG, "Command handled locally via AloneLocalCommandRouter: ${localResult.actionType}")
            recordAssistantTurnToChatHistory(cleanCommand, localResult.spokenResponse)
            if (isTtsEnabled && localResult.spokenResponse.isNotBlank()) {
                speakResponse(localResult.spokenResponse)
            }
            // User requested: Fix disturbing frame respond
            // For device & app actions, do NOT show the disturbing bottom result card frame!
            // Dismiss assistant immediately so the destination app is fully accessible without obstruction.
            dismissSession()
            return
        }

        // ========================================================================
        // NATURAL INTERACTION ENGINE & GPT-6 NATURAL RESPONSE INTELLIGENCE
        // Drives Intent -> Goal -> Decision -> Plan -> Observe -> Act -> Verify -> Natural Response
        // ========================================================================
        Log.i(TAG, "[NATURAL-INTERACTION] Processing command via NaturalInteractionEngine: \"$cleanCommand\"")
        setState(AssistantState.PROCESSING)
        postEvent(AssistantEvent.ThinkingStarted)

        scope.launch {
            try {
                executeNaturalLanguageQuery(cleanCommand)
            } catch (e: Exception) {
                Log.e(TAG, "Error in natural interaction agent loop: ${e.message}", e)
                postEvent(AssistantEvent.AssistantError(e.message ?: "Execution error"))
                speakResponse("I couldn't process that request right now.")
            }
        }
    }

    /**
     * Executes user voice/text input through the complete Natural Language Voice Assistant pipeline.
     */
    suspend fun executeNaturalLanguageQuery(query: String): String {
        val a11y = com.alone.accessibility.AloneAccessibilityService.instance
        val activePkg = a11y?.currentForegroundPackage?.ifBlank { null }
            ?: screenContextManager.currentContext.packageName ?: ""
        if (activePkg.isNotBlank()) {
            naturalInteractionEngine.conversationManager.contextManager.updateCurrentApp(activePkg, activePkg)
        }

        // 0. Direct CALL_CONTACT handling via CallController & Telecom
        val parsedCall = com.alone.brain.IntentParser.fallbackParse(query)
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

            Log.i(TAG, "[CALL] Routing query to CallController: \"$query\" -> contact: $contactName (mode: $mode)")
            val callController = com.alone.calling.CallController.getInstance(context)
            val callResult = callController.handleCallRequest(
                contactName = contactName,
                mode = mode,
                explicitPhoneNumber = phone?.takeIf { it.isNotBlank() }
            )
            val responseText = callResult.message
            recordAssistantTurnToChatHistory(query, responseText)
            if (isTtsEnabled && responseText.isNotBlank()) {
                speakResponse(responseText)
            }
            dismissSession()
            return responseText
        }

        // 1. Direct Control Stone 1.0 handling for app & media control (e.g. YouTube Agent)
        val controlRouter = com.alone.control.ControlStoneRouter()
        if (controlRouter.isControlRequest(query, activePkg)) {
            val task = controlRouter.routeToTask(query, activePkg)
            if (task != null) {
                Log.i(TAG, "[CONTROL] Routing query to Control Stone 1.0: \"$query\" -> task: ${task.taskId}")
                val controlStone = com.alone.control.ControlStone.getInstance(context)
                val result = controlStone.executeTask(task)
                val responseText = if (result.success) {
                    (result.data as? Map<*, *>)?.get("message") as? String ?: "Playing a ${task.parameters["query"]} video on YouTube."
                } else {
                    result.error ?: "I couldn't complete the control task on YouTube."
                }
                recordAssistantTurnToChatHistory(query, responseText)
                if (isTtsEnabled) {
                    speakResponse(responseText)
                }
                // For media & app control tasks, do NOT show disturbing card frame
                dismissSession()
                return responseText
            }
        }

        // 2. Direct ALONE Chatbot & Knowledge Query handling (e.g. Claude AI new features, questions, searches)
        if (isChatbotOrSearchQuery(query)) {
            Log.i(TAG, "Executing query via ALONE Chatbot Intelligence: \"$query\"")
            val chatbotResult = fetchChatbotResult(query)
            hasActiveResultCard = true
            postEvent(AssistantEvent.AssistantResultAvailable(chatbotResult))
            if (isTtsEnabled) {
                val rawVoice = chatbotResult.voiceExplanation.ifBlank { chatbotResult.summary }
                val voiceToSpeak = com.alone.speech.NaturalVoiceSpeechFormatter.extractSpeechSummary(rawVoice)
                speakResponse(voiceToSpeak)
            } else {
                postEvent(AssistantEvent.ResponseCompleted)
                finishInteractionCycle(autoDismissDelayMs = 4000L)
            }
            recordAssistantTurnToChatHistory(query, chatbotResult.summary)
            return chatbotResult.summary
        }

        // 2. Natural Interaction Engine for Device Tasks and Assistant Actions
        val userMessage = com.alone.naturallanguage.models.UserMessage(
            text = query,
            source = com.alone.naturallanguage.models.MessageSource.VOICE
        )

        val response = naturalInteractionEngine.handleMessage(userMessage)

        // If the natural response was a completed device action (e.g. opened app), dismiss without disturbing card
        val taskResult = naturalInteractionEngine.activeTaskContext?.finalResult
        val isDeviceAction = taskResult != null &&
            taskResult.action != "answer" &&
            taskResult.action != "clarify" &&
            taskResult.action != "chat"
        if (isDeviceAction) {
            recordAssistantTurnToChatHistory(query, response.text)
            if (isTtsEnabled && response.shouldSpeak) {
                speakResponse(response.text)
            }
            dismissSession(force = true)
            return response.text
        } else if (response.text.length > 55 && !response.text.startsWith("Opened") && !response.text.startsWith("Launching")) {
            val card = AssistantResult(
                type = com.alone.assistant.results.ResultType.WEBPAGE_OR_SUMMARY,
                title = query.replaceFirstChar { it.uppercase() },
                summary = response.text,
                source = "ALONE Assistant"
            )
            hasActiveResultCard = true
            postEvent(AssistantEvent.AssistantResultAvailable(card))
        }

        if (isTtsEnabled && response.shouldSpeak) {
            speakResponse(response.text)
        } else {
            postEvent(AssistantEvent.ResponseCompleted)
            finishInteractionCycle(autoDismissDelayMs = 4000L)
        }
        recordAssistantTurnToChatHistory(query, response.text)
        return response.text
    }

    private val chatSearchEngine by lazy { com.alone.brain.web.AloneWebSearchEngine() }
    private val chatAnswerSynthesizer by lazy { com.alone.chat.AnswerSynthesizer() }

    private fun recordAssistantTurnToChatHistory(query: String, answer: String) {
        if (query.isBlank() || answer.isBlank()) return
        try {
            val cm = com.alone.chat.ConversationManager.getInstance(context)
            val convo = cm.activeConversation.value
            val userMsg = com.alone.chat.ChatMessage(
                id = java.util.UUID.randomUUID().toString(),
                conversationId = convo.id,
                role = com.alone.chat.MessageRole.USER,
                content = query.trim(),
                timestamp = System.currentTimeMillis()
            )
            cm.addMessageToActive(userMsg)

            val assistantMsg = com.alone.chat.ChatMessage(
                id = java.util.UUID.randomUUID().toString(),
                conversationId = convo.id,
                role = com.alone.chat.MessageRole.ASSISTANT,
                content = answer.trim(),
                status = com.alone.chat.MessageStatus.SUCCESS,
                timestamp = System.currentTimeMillis()
            )
            cm.addMessageToActive(assistantMsg)
            Log.i(TAG, "Recorded assistant interaction turn into ALONE Chatbot conversation ${convo.id}")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to record assistant turn to chat history: ${e.message}")
        }
    }

    /**
     * Checks if a user command is an informational inquiry or search for the ALONE Chatbot.
     */
    fun isChatbotOrSearchQuery(query: String): Boolean {
        if (com.alone.brain.person.PersonProfileRegistry.isPersonQuery(query)) {
            return true
        }
        if (com.alone.brain.QuestionDecomposer.isInformationalQuestion(query)) {
            return true
        }
        val lower = query.lowercase().trim()
        val keywords = listOf(
            "claude", "anthropic", "chatgpt", "gpt", "gemini", "mistral", "llama", "deepseek",
            "feature", "features", "new features", "know about", "what is", "what are", "tell me about",
            "explain", "search", "search for", "find out", "who is", "why", "how does", "summarize",
            "news about", "information about", "latest on", "update on", "can u know", "can you know",
            "details of", "tell me", "employee", "employees", "headcount", "workforce", "how many",
            "revenue", "earnings", "valuation", "salary", "net worth", "ceo", "founder", "price",
            "i want", "i need", "stats", "statistics", "history of", "who was", "where is", "when did",
            "rag", "rag ai", "definition", "defination", "meaning of", "satya", "nadella", "pichai", "musk"
        )
        return keywords.any { lower.contains(it) }
    }

    /**
     * Fetches rich synthesized knowledge from the ALONE Chatbot (Stone 1.0 Brain + Realtime Web).
     */
    suspend fun fetchChatbotResult(query: String): AssistantResult = withContext(Dispatchers.IO) {
        val decomposed = com.alone.brain.QuestionDecomposer.decompose(query)

        // 1. Direct Person Profile Lookup (e.g. Satya Nadella, Sundar Pichai, Elon Musk, etc.)
        val registeredPerson = com.alone.brain.person.PersonProfileRegistry.findProfile(query)
            ?: com.alone.brain.person.PersonProfileRegistry.findProfile(decomposed.coreSubject)
        if (registeredPerson != null) {
            return@withContext registeredPerson.toAssistantResult()
        }

        // 2. ALONE Unified Intelligence Pipeline via Vercel Cloud Engine
        try {
            val pipelineClient = com.alone.brain.StoneClient(context = context)
            val pipelineRes = pipelineClient.executePipeline(query)
            val answer = pipelineRes.optString("answer", "")
            if (answer.isNotBlank()) {
                val naturalSpeechExplanation = com.alone.speech.NaturalVoiceSpeechFormatter.extractSpeechSummary(answer)
                return@withContext AssistantResult(
                    type = com.alone.assistant.results.ResultType.WEBPAGE_OR_SUMMARY,
                    title = decomposed.structuredTitle,
                    summary = answer,
                    source = "ALONE Cloud Engine",
                    voiceExplanation = naturalSpeechExplanation
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vercel ALONE Pipeline query fallback: ${e.message}")
        }

        val webResults = chatSearchEngine.searchWeb(decomposed.searchOptimizedQuery, maxResults = 5)

        // 2. Dynamic Person Profile Extraction from web search snippets if query is about a person
        if (com.alone.brain.person.PersonProfileRegistry.isPersonQuery(query) && webResults.isNotEmpty()) {
            val dynamicPerson = com.alone.brain.person.PersonProfileRegistry.extractFromSnippets(
                personName = decomposed.coreSubject,
                snippets = webResults.map { it.snippet }
            )
            return@withContext dynamicPerson.toAssistantResult()
        }

        val synthesizedAnswer = chatAnswerSynthesizer.synthesizeAnswer(query, webResults)
        
        val naturalSpeechExplanation = com.alone.speech.NaturalVoiceSpeechFormatter.extractSpeechSummary(synthesizedAnswer)

        return@withContext AssistantResult(
            type = com.alone.assistant.results.ResultType.WEBPAGE_OR_SUMMARY,
            title = decomposed.structuredTitle,
            summary = synthesizedAnswer,
            source = "Stone 1.0 & Web Search",
            voiceExplanation = naturalSpeechExplanation
        )
    }

    private fun onSpeechError(error: String) {
        Log.w(TAG, "Speech error encountered: $error")
        cancelCommandTimeout()
        if (error.contains("timeout", ignoreCase = true) ||
            error.contains("no match", ignoreCase = true) ||
            error.contains("no speech", ignoreCase = true)
        ) {
            postEvent(AssistantEvent.Timeout)
            setState(AssistantState.STANDBY)
            mainHandler.post {
                disableMic()
                audioStateManager.transitionTo(AudioMode.IDLE_MODE)
            }
        } else {
            postEvent(AssistantEvent.AssistantError(error))
            finishInteractionCycle(autoDismissDelayMs = 2500L)
        }
    }

    // ==========================================
    // 3. NATURAL RESPONSE & RETURN TO STANDBY
    // ==========================================

    private fun speakResponse(text: String) {
        if (!isTtsEnabled) {
            Log.i(TAG, "[ALONE-PIPELINE] TTS stopped from ALONE side: Skipping vocal response: \"$text\"")
            postEvent(AssistantEvent.ResponseStarted(text))
            postEvent(AssistantEvent.ResponseCompleted)
            disableMic()
            finishInteractionCycle(autoDismissDelayMs = 1200L)
            return
        }
        setState(AssistantState.RESPONDING)
        audioStateManager.transitionTo(AudioMode.TTS_MODE)
        postEvent(AssistantEvent.ResponseStarted(text))

        voiceManager.speak(
            text = text,
            priority = SpeechPriority.USER_INTERACTION,
            onAudioEnergy = { energy ->
                visualizerController.onAudioEnergy(energy, isTts = true)
                postEvent(AssistantEvent.AudioLevelChanged(energy, isTts = true))
            },
            onComplete = {
                postEvent(AssistantEvent.ResponseCompleted)
                // Conversation follow-up loop intentionally disabled:
                // Mic must NOT auto-reopen after a response — user must explicitly tap mic again.
                // This eliminates the continuous background green mic indicator.
                disableMic()
                finishInteractionCycle(autoDismissDelayMs = 3500L)
            }
        )
    }

    /**
     * Reads aloud the provided text content using the ALONE voice system.
     */
    fun readAloud(text: String) {
        if (text.isBlank() || !isTtsEnabled) return
        if (voiceManager.isSpeaking()) {
            voiceManager.stop()
            postEvent(AssistantEvent.ResponseCompleted)
            disableMic()
        } else {
            speakResponse(text)
        }
    }

    /**
     * Completes interaction cycle:
     * - Stops microphone completely
     * - Transitions to STANDBY
     * - Retains Liquid Wave visualizer on screen until explicit user exit
     */
    fun finishInteractionCycle(autoDismissDelayMs: Long = 3500L) {
        mainHandler.post {
            cancelCommandTimeout()
            // Fully release mic — user must re-tap to speak again
            disableMic()
            audioStateManager.transitionTo(AudioMode.IDLE_MODE)
            setState(AssistantState.STANDBY)
            if (activeMessageEvent != null && !hasActiveResultCard) {
                dismissSession(force = true)
                return@post
            }
            // Auto-dismissal intentionally disabled for general interaction:
            // Liquid wave stays visible on screen in standby until user explicitly exits.
            cancelInactivityTimer()
            Log.i(TAG, "Interaction cycle finished -> assistant in STANDBY (waiting for user input or exit)")
        }
    }

    fun onOrbTapped() {
        Log.i(TAG, "Liquid orb tapped: Manual push-to-talk activated.")
        cancelInactivityTimer()
        cancelCommandTimeout()
        enableMicForOneCommand()   // User explicitly tapped — allow one mic session
        if (voiceManager.isSpeaking()) {
            voiceManager.stop()
            postEvent(AssistantEvent.ResponseCompleted)
            activateCommandListening(isFollowUp = false)
        } else {
            startVoiceInteractionFlow()
        }
    }

    fun scheduleInactivityDismissal(delayMs: Long = 3500L) {
        // Auto-dismissal intentionally disabled:
        // The Liquid Wave overlay remains visible on screen until user explicitly exits via Close button, backdrop, or back gesture.
        cancelInactivityTimer()
        Log.d(TAG, "scheduleInactivityDismissal: Ignored. Overlay retained until user exits.")
    }

    fun cancelInactivityTimer() {
        dismissTimerRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissTimerRunnable = null
        commandTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        commandTimeoutRunnable = null
    }

    fun dismissSession(force: Boolean = false) {
        if (hasActiveResultCard && !force) {
            Log.i(TAG, "dismissSession called while result card is active — retained on screen for user reading.")
            return
        }
        hasActiveResultCard = false
        cancelInactivityTimer()
        disableMic()               // Always kill mic on dismiss
        voiceManager.stop()
        ttsManager.stop()
        clearActiveMessageEvent()
        var dismissed = false
        val finishDismiss = {
            if (!dismissed) {
                dismissed = true
                postEvent(AssistantEvent.SessionDismissed)
                setState(AssistantState.STANDBY)
                // IDLE always — no wake-word background listener re-enabled on dismiss
                audioStateManager.transitionTo(AudioMode.IDLE_MODE)
            }
        }
        visualizerController.dismiss {
            finishDismiss()
        }
        // Fallback in case visualizer animation is cancelled or view is not attached
        mainHandler.postDelayed({
            finishDismiss()
        }, 600L)
    }
}
