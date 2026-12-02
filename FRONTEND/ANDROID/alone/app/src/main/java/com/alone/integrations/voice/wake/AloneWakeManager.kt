package com.alone.integrations.voice.wake

import android.content.Context
import android.util.Log
import com.alone.assistant.AloneAssistantController
import com.alone.assistant.AloneAudioStateManager
import com.alone.assistant.AudioMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Production manager integrating the new AloneWakeController with the existing
 * ALONE voice pipeline: AloneAssistantController, AloneAudioStateManager,
 * and VoiceInteractionSession.
 */
class AloneWakeManager private constructor(private val context: Context) : 
    AloneWakeActivationHandler, AloneWakeSessionCoordinator {

    companion object {
        private const val TAG = "AloneWakeManager"

        @Volatile
        private var instance: AloneWakeManager? = null

        fun getInstance(context: Context): AloneWakeManager {
            return instance ?: synchronized(this) {
                instance ?: AloneWakeManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val settings = AloneWakeSettings(context)
    
    // Coordinated Dual-Path Detection (Phase 4 Software Neural + Phase 5 Hardware DSP)
    val softwareAdapter = AloneNeuralWakeDetectionAdapter(context)
    val hardwareAdapter = AloneHardwareWakeAdapter(context) { com.alone.assistant.AloneVoiceInteractionService.instance }
    val modeCoordinator = AloneWakeModeCoordinator(context, softwareAdapter, hardwareAdapter)

    val controller = AloneWakeController(
        context = context,
        config = settings.toConfig(),
        detectionAdapter = modeCoordinator
    )

    val state: StateFlow<AloneWakeState> = controller.state

    init {
        controller.setActivationHandler(this)
        controller.setSessionCoordinator(this)

        // Listen to existing system AudioStateManager to prevent microphone collisions
        try {
            val audioStateManager = AloneAssistantController.getOrCreate(context).audioStateManager
            audioStateManager.addListener { mode ->
                scope.launch {
                    when (mode) {
                        AudioMode.LISTENING_MODE -> controller.notifyListening()
                        AudioMode.THINKING_MODE -> controller.notifyProcessing()
                        AudioMode.TTS_MODE -> controller.notifyResponding()
                        AudioMode.IDLE_MODE -> controller.notifySessionEnded()
                        AudioMode.WAKE_WORD_MODE -> controller.notifyMicrophoneReleased()
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioStateManager integration deferred: ${e.message}")
        }

        // Bridge to existing local detector
        try {
            val legacyManager = AloneAssistantController.getOrCreate(context).wakeWordManager
            legacyManager.addWakeWordListener { keyword ->
                controller.onKeywordDetected(keyword)
            }
        } catch (e: Exception) {
            Log.w(TAG, "WakeWordManager bridge deferred: ${e.message}")
        }
    }

    fun start(): Boolean {
        return controller.enable()
    }

    fun stop() {
        controller.disable()
    }

    fun simulateWake(keyword: String = "ALONE") {
        controller.onKeywordDetected(keyword)
    }

    // --- AloneWakeSessionCoordinator Implementation ---

    override fun isVoiceSessionActive(): Boolean {
        return try {
            val assistantController = AloneAssistantController.getOrCreate(context)
            val currentMode = assistantController.audioStateManager.currentMode
            currentMode != AudioMode.IDLE_MODE && currentMode != AudioMode.WAKE_WORD_MODE
        } catch (e: Exception) {
            false
        }
    }

    override fun startVoiceSession(activation: AloneWakeActivation): Boolean {
        Log.i(TAG, "Starting voice session for activation: ${activation.keyword} (id=${activation.eventId})")
        return try {
            // 1. Release wake detector hold on microphone
            modeCoordinator.pauseMonitoring()

            // 2. Launch AloneAssistantActivity with AUTO_LISTEN=true so the 3D Liquid Neural Core opens seamlessly
            val intent = android.content.Intent(context, com.alone.assistant.AloneAssistantActivity::class.java).apply {
                putExtra("AUTO_LISTEN", true)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)

            // 3. Coordinate with system assistant state manager
            try {
                val assistantController = AloneAssistantController.getOrCreate(context)
                assistantController.audioStateManager.transitionTo(AudioMode.LISTENING_MODE)
            } catch (e: Exception) {
                Log.w(TAG, "Assistant controller transition warning: ${e.message}")
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error starting voice session from coordinator", e)
            false
        }
    }

    override fun onSessionFinished() {
        Log.i(TAG, "Session finished notification received in coordinator")
        try {
            val assistantController = AloneAssistantController.getOrCreate(context)
            if (assistantController.audioStateManager.currentMode != AudioMode.WAKE_WORD_MODE) {
                assistantController.audioStateManager.transitionTo(AudioMode.WAKE_WORD_MODE)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error restoring audio mode to WAKE_WORD_MODE: ${e.message}")
        }
    }

    // --- AloneWakeActivationHandler Implementation ---

    override fun onWakeActivated(activation: AloneWakeActivation) {
        Log.i(TAG, "Wake confirmed: \"${activation.keyword}\" at ${activation.detectedAtMillis}. Handing off to existing ALONE voice assistant.")
        scope.launch {
            try {
                startVoiceSession(activation)
            } catch (e: Exception) {
                Log.e(TAG, "Error handling wake activation", e)
            }
        }
    }

    override fun onSessionCompleted() {
        Log.i(TAG, "Voice session finished. Returning wake controller to standby.")
        onSessionFinished()
    }

    override fun onWakeError(error: AloneWakeError) {
        Log.w(TAG, "Wake error encountered: ${error::class.java.simpleName} - ${error.message}")
    }
}
