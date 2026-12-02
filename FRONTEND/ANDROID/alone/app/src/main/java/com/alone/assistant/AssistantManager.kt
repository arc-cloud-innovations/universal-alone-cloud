package com.alone.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.alone.actions.ActionExecutor
import com.alone.actions.ActionRegistry
import com.alone.brain.AloneBrain
import com.alone.brain.MistralClient
import com.alone.security.AuditLogger
import com.alone.speech.SpeechToText
import com.alone.speech.TextToSpeech
import com.alone.verification.ActionVerifier
import com.alone.wakeword.PicovoiceWakeWordEngine
import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Assistant Manager with Picovoice AI Wake-Word Integration.
 * Operates in two distinct states:
 * 1. STANDBY: Monitors locally for wake-word ("Hey ALONE" / Picovoice). Does NOT stream or listen for commands.
 * 2. ACTIVE: When wake-word triggers, pauses wake engine and actively listens for user voice commands.
 */
class AssistantManager(private val context: Context) {

    companion object {
        private const val TAG = "AssistantManager"
        @Volatile
        var instance: AssistantManager? = null
            private set

        fun getOrCreate(context: Context): AssistantManager {
            return instance ?: synchronized(this) {
                instance ?: AssistantManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())

    // Subsystems
    val actionRegistry = ActionRegistry()
    private val mistralClient = MistralClient()
    private val actionExecutor = ActionExecutor(context, actionRegistry, mistralClient)
    private val actionVerifier = ActionVerifier(context)
    private val aloneBrain = AloneBrain(mistralClient, actionRegistry)

    var textToSpeech: TextToSpeech? = null
        private set
    var speechToText: SpeechToText? = null
        private set
    var wakeWordEngine: PicovoiceWakeWordEngine? = null
        private set

    // Screen Context & Live Sharing
    var lastScreenText: String = ""
        private set
    var lastScreenshot: Bitmap? = null
        private set

    // State & Listeners
    var currentState: AssistantState = AssistantState.IDLE
        private set
    private val stateListeners = mutableListOf<(AssistantState, String) -> Unit>()
    private val transcriptListeners = mutableListOf<(speaker: String, text: String) -> Unit>()
    private val rmsListeners = mutableListOf<(Float) -> Unit>()
    private val resultListeners = mutableListOf<(com.alone.assistant.results.AssistantResult) -> Unit>()

    init {
        initSubsystems()
    }

    private fun initSubsystems() {
        textToSpeech = TextToSpeech(context)

        speechToText = SpeechToText(
            context = context,
            onResult = { query ->
                onUserSpeechCaptured(query)
            },
            onPartialResult = { partial ->
                if (textToSpeech?.isSpeaking == true) {
                    textToSpeech?.stop()
                }
                notifyTranscript("User", partial)
            },
            onRmsChangedCallback = { rms ->
                mainHandler.post {
                    for (listener in rmsListeners) {
                        listener(rms)
                    }
                }
            },
            onError = { err ->
                Log.w(TAG, "STT Error encountered: $err")
                onSpeechError(err)
            }
        )

        AloneAssistantController.getOrCreate(context).addEventListener { event ->
            mainHandler.post {
                when (event) {
                    is AssistantEvent.SystemReady -> setState(AssistantState.IDLE, "Waiting for \"Hey ALONE\"...")
                    is AssistantEvent.WakeWordDetected -> {
                        notifyTranscript("System", "Wake word \"${event.keyword}\" detected.")
                    }
                    is AssistantEvent.ListeningStarted -> setState(AssistantState.LISTENING, "Listening...")
                    is AssistantEvent.PartialSpeech -> notifyTranscript("User", event.text)
                    is AssistantEvent.UserCommand -> notifyTranscript("User", event.text)
                    is AssistantEvent.ThinkingStarted -> setState(AssistantState.THINKING, "Thinking...")
                    is AssistantEvent.ToolStarted -> setState(AssistantState.EXECUTING, "Executing ${event.tool}...")
                    is AssistantEvent.VerificationStarted -> setState(AssistantState.VERIFYING, "Verifying action...")
                    is AssistantEvent.ResponseStarted -> {
                        setState(AssistantState.SPEAKING, "Responding...")
                        notifyTranscript("ALONE", event.responseText)
                    }
                    is AssistantEvent.ResponseCompleted -> setState(AssistantState.IDLE, "Ready.")
                    is AssistantEvent.AudioLevelChanged -> {
                        for (listener in rmsListeners) {
                            listener(event.rms)
                        }
                    }
                    is AssistantEvent.AssistantError -> setState(AssistantState.ERROR, event.error)
                    else -> {}
                }
            }
        }
    }

    fun addStateListener(listener: (AssistantState, String) -> Unit) {
        stateListeners.add(listener)
        listener(currentState, "")
    }

    fun removeStateListener(listener: (AssistantState, String) -> Unit) {
        stateListeners.remove(listener)
    }

    fun addTranscriptListener(listener: (speaker: String, text: String) -> Unit) {
        transcriptListeners.add(listener)
    }

    fun removeTranscriptListener(listener: (speaker: String, text: String) -> Unit) {
        transcriptListeners.remove(listener)
    }

    fun addRmsListener(listener: (Float) -> Unit) {
        rmsListeners.add(listener)
    }

    fun removeRmsListener(listener: (Float) -> Unit) {
        rmsListeners.remove(listener)
    }

    fun addResultListener(listener: (com.alone.assistant.results.AssistantResult) -> Unit) {
        resultListeners.add(listener)
    }

    fun removeResultListener(listener: (com.alone.assistant.results.AssistantResult) -> Unit) {
        resultListeners.remove(listener)
    }

    fun notifyResult(result: com.alone.assistant.results.AssistantResult) {
        mainHandler.post {
            for (listener in resultListeners) {
                listener(result)
            }
        }
    }

    private fun setState(state: AssistantState, detail: String = "") {
        currentState = state
        mainHandler.post {
            for (listener in stateListeners) {
                listener(state, detail)
            }
        }
    }

    private fun notifyTranscript(speaker: String, text: String) {
        mainHandler.post {
            for (listener in transcriptListeners) {
                listener(speaker, text)
            }
        }
    }

    /**
     * Start wake-word listening mode.
     * Standby state: waits for "Hey ALONE" or Picovoice keyword.
     */
    /**
     * Start wake-word listening mode.
     * Standby state: delegates to AloneAssistantController for unified microphone ownership.
     */
    fun startWakeWordListening() {
        Log.i(TAG, "Starting wake-word listening via AloneAssistantController.")
        AloneAssistantController.getOrCreate(context).onSystemAssistantReady()
        setState(AssistantState.IDLE, "Waiting for \"Hey ALONE\"...")
    }

    fun stopWakeWordListening() {
        Log.i(TAG, "Stopping wake-word listening via AloneAssistantController.")
        AloneAssistantController.getOrCreate(context).onSystemAssistantShutdown()
        setState(AssistantState.IDLE, "Assistant paused")
    }

    @Volatile
    var isSessionActive: Boolean = false
        private set

    var onSessionDismissRequested: (() -> Unit)? = null

    private var dismissRunnable: Runnable? = null

    /**
     * Called when the assistant overlay is active on screen.
     * Turns on the microphone for the first command.
     */
    fun startActiveSession() {
        Log.i(TAG, "Assistant session active. Opening microphone for user command.")
        isSessionActive = true
        cancelPendingDismissal()
        wakeWordEngine?.pause()
        speechToText?.cancelListening()
        activateCommandListening()
    }

    /**
     * Called when the user exits or dismisses the assistant screen.
     */
    fun exitActiveSession() {
        if (!isSessionActive) return
        Log.i(TAG, "User exited assistant screen. Returning to wake-word standby.")
        isSessionActive = false
        cancelPendingDismissal()
        speechToText?.stopListening()
        speechToText?.cancelListening()
        onSessionDismissRequested?.invoke()
        mainHandler.removeCallbacksAndMessages(null)
        // Ensure silent background wake-word listening is resumed
        wakeWordEngine?.applyCooldown(2000L)
        wakeWordEngine?.resume()
        setState(AssistantState.IDLE, "Ready. Say \"listen to me\"")
    }

    /**
     * Wake word was spoken ("listen to me" or "Hey ALONE"):
     * Pause silent wake detector, show visualizer overlay, and turn ON command mic.
     */
    private fun onWakeWordTriggered(keyword: String) {
        Log.i("[ALONE-WAKE]", "Wake word detected: $keyword. Opening command mic.")
        notifyTranscript("System", "Wake word \"$keyword\" detected.")
        wakeWordEngine?.pause()

        // Show assistant session overlay over active screen
        com.alone.assistant.AloneVoiceInteractionService.showAssistantSession()
        startActiveSession()
    }

    /**
     * Manually activate ALONE command capture (e.g. Assist gesture or tap).
     */
    fun triggerCommandCapture() {
        com.alone.assistant.AloneVoiceInteractionService.showAssistantSession()
        startActiveSession()
    }

    /**
     * Turns ON the microphone on-demand to listen for the user's command.
     */
    fun activateCommandListening() {
        cancelPendingDismissal()
        wakeWordEngine?.pause()
        setState(AssistantState.LISTENING, "Listening for command...")
        speechToText?.startListening()
    }

    /**
     * Called when a command execution cycle finishes and the voice response has been spoken.
     * Crucial: Stops the command microphone so it NEVER continuously records.
     * Transitions state to IDLE and resumes silent background wake-word listening for "listen to me".
     */
    fun finishCommandCycle(autoDismissDelayMs: Long = 5000L) {
        mainHandler.post {
            // 1. Turn OFF command microphone
            speechToText?.stopListening()
            setState(AssistantState.IDLE, "Ready. Say \"listen to me\" or tap orb")

            // 2. Resume silent background wake-word detector
            wakeWordEngine?.resume()

            // 3. Auto-dismissal intentionally disabled:
            // The Liquid Wave overlay remains visible on screen until user explicitly exits via Close button, backdrop, or back gesture.
            cancelPendingDismissal()
        }
    }

    fun scheduleSessionDismissal(delayMs: Long = 5000L) {
        // Auto-dismissal intentionally disabled:
        // Liquid wave stays active until user explicitly exits.
        cancelPendingDismissal()
        Log.d(TAG, "scheduleSessionDismissal: Ignored. Overlay retained until user exits.")
    }

    fun cancelPendingDismissal() {
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
    }

    /**
     * Called when the user taps the water ball wave orb.
     * Manually turns on the microphone to listen for commands on-demand.
     */
    fun onOrbTapped() {
        Log.i(TAG, "Liquid orb tapped by user. Activating command listening on-demand.")
        cancelPendingDismissal()
        if (textToSpeech?.isSpeaking == true) {
            textToSpeech?.stop()
        }
        if (!isSessionActive) {
            startActiveSession()
        } else {
            activateCommandListening()
        }
    }

    fun pauseListeningInSession() {
        Log.i(TAG, "pauseListeningInSession requested by user.")
        speechToText?.stopListening()
        setState(AssistantState.IDLE, "Microphone paused")
    }

    fun resumeListeningInSession() {
        Log.i(TAG, "resumeListeningInSession requested by user.")
        activateCommandListening()
    }

    /**
     * Updates cached screen text and screenshot captured during VoiceInteractionSession assist callbacks.
     */
    fun updateScreenContext(text: String, screenshot: Bitmap?) {
        if (text.isNotBlank()) {
            lastScreenText = text
        }
        if (screenshot != null) {
            lastScreenshot = screenshot
        }
        Log.d(TAG, "Screen context updated (text len: ${lastScreenText.length}, hasScreenshot: ${lastScreenshot != null})")
    }

    /**
     * Analyzes and reads aloud what is currently visible on screen.
     */
    fun analyzeScreenContext() {
        if (lastScreenText.isNotBlank()) {
            val preview = lastScreenText.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() && it.length > 2 }
                .take(5)
                .joinToString(". ")

            val query = "What's on my screen"
            notifyTranscript("User", query)
            setState(AssistantState.PROCESSING, "Analyzing screen with Live...")

            val response = if (preview.isNotBlank()) {
                "On your screen, I see: $preview"
            } else {
                "I see the active window on your screen. What would you like to know about it?"
            }

            setState(AssistantState.SPEAKING, response)
            notifyTranscript("ALONE", response)
            textToSpeech?.speak(response) {
                finishCommandCycle()
            }
        } else {
            val msg = "I'm ready to share your screen with Live. Ask me anything about what's displayed."
            setState(AssistantState.SPEAKING, msg)
            notifyTranscript("ALONE", msg)
            textToSpeech?.speak(msg) {
                finishCommandCycle()
            }
        }
    }

    fun executeCommand(query: String) {
        onUserSpeechCaptured(query)
    }

    private fun onUserSpeechCaptured(query: String) {
        if (textToSpeech?.isSpeaking == true) {
            textToSpeech?.stop()
        }
        notifyTranscript("User", query)
        setState(AssistantState.PROCESSING, "Thinking...")
        AuditLogger.log("COMMAND_CAPTURED", "Query: $query")

        val session = AssistantSession.createCurrent(context).apply {
            rawQuery = query
            screenContextText = lastScreenText
            hasScreenContext = lastScreenText.isNotBlank() || lastScreenshot != null
        }

        scope.launch {
            try {
                val clean = query.trim().lowercase()

                // Fast cancel handling
                if (clean in listOf("stop", "cancel", "cancel task", "abort")) {
                    val msg = "Cancelled."
                    setState(AssistantState.SPEAKING, msg)
                    notifyTranscript("ALONE", msg)
                    textToSpeech?.speak(msg) {
                        finishCommandCycle()
                    }
                    return@launch
                }

                // Standard ACTION MODE or TALK MODE
                // 1. Brain Intent Analysis & Planning
                setState(AssistantState.THINKING, "Thinking...")
                val (plan, intent) = aloneBrain.processCommand(query, session)
                Log.i(TAG, "Intent: ${intent.intent} | Target: ${intent.target} | Allowed: ${plan.isAllowed} (Reason: ${plan.reason})")

                if (!plan.isAllowed) {
                    if (plan.reason.contains("I don't know how to do that yet", ignoreCase = true) || intent.intent == "UNKNOWN") {
                        Log.i(TAG, "Unknown command intercepted. Resolving via Mistral Brain / Knowledge Provider.")
                        setState(AssistantState.EXECUTING, "Consulting Mistral AI Brain...")
                        val res = actionExecutor.toolRegistry.knowledgeProvider.answerQuestion(query)
                        notifyResult(res)
                        setState(AssistantState.SPEAKING, res.voiceExplanation)
                        notifyTranscript("ALONE", res.voiceExplanation)
                        textToSpeech?.speak(res.voiceExplanation) {
                            finishCommandCycle()
                        }
                        return@launch
                    }

                    setState(AssistantState.SPEAKING, plan.reason)
                    notifyTranscript("ALONE", plan.reason)
                    textToSpeech?.speak(plan.reason) {
                        finishCommandCycle()
                    }
                    return@launch
                }

                // 2. Action Execution
                setState(AssistantState.EXECUTING, "Executing ${intent.intent}...")
                val result = actionExecutor.execute(intent)
                val assistantRes = actionExecutor.lastAssistantResult
                if (assistantRes != null) {
                    notifyResult(assistantRes)
                }

                // 3. Action Verification & Observation
                setState(AssistantState.VERIFYING, "Verifying...")
                val verified = actionVerifier.verify(intent.intent, intent.target, result)
                Log.i(TAG, "Action verified: $verified")

                // 4. Natural Voice Response (Text speak only after task or command executes successfully)
                val response = if (assistantRes != null && assistantRes.voiceExplanation.isNotBlank()) {
                    assistantRes.voiceExplanation
                } else {
                    aloneBrain.generateVoiceResponse(intent, result, verified, query)
                }
                setState(AssistantState.COMPLETED, "Completed")
                setState(AssistantState.SPEAKING, response)
                notifyTranscript("ALONE", response)

                textToSpeech?.speak(response) {
                    // Turn OFF command mic and resume silent background wake-word listening
                    finishCommandCycle()
                }

            } catch (e: Exception) {
                Log.e(TAG, "Error processing command: ${e.message}", e)
                setState(AssistantState.ERROR, e.message ?: "An error occurred")
                textToSpeech?.speak("Sorry, I encountered an error.") {
                    finishCommandCycle()
                }
            }
        }
    }

    private fun onSpeechError(error: String) {
        Log.d(TAG, "Command capture ended/error: $error. isSessionActive=$isSessionActive")
        finishCommandCycle(autoDismissDelayMs = 3000L)
    }

    /**
     * Once session exits, return to idle standby and resume silent wake-word listening.
     */
    private fun returnToWakeWordMode(delayMs: Long = 600L) {
        mainHandler.postDelayed({
            if (isSessionActive) return@postDelayed
            speechToText?.stopListening()
            setState(AssistantState.IDLE, "Ready. Say \"listen to me\"")
            wakeWordEngine?.resume()
        }, delayMs)
    }

    fun cancelListening() {
        speechToText?.cancelListening()
        returnToWakeWordMode()
    }

    fun release() {
        stopWakeWordListening()
        wakeWordEngine?.stop()
        speechToText?.release()
        textToSpeech?.release()
    }
}
