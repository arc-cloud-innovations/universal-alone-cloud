package com.alone.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Explicit states of an active ALONE Voice Session.
 */
enum class VoiceSessionState {
    IDLE,
    LISTENING,
    TRANSCRIBING,
    UNDERSTANDING,
    THINKING,
    EXECUTING,
    OBSERVING,
    VERIFYING,
    RESPONDING,
    SPEAKING,
    INTERRUPTED,
    ERROR;

    val isListening: Boolean get() = this == LISTENING
    val isBusy: Boolean get() = this in listOf(TRANSCRIBING, UNDERSTANDING, THINKING, EXECUTING, OBSERVING, VERIFYING, RESPONDING)
    val isSpeaking: Boolean get() = this == SPEAKING
}

/**
 * Manages the lifecycle, state transitions, and interruption of an ALONE Voice Session.
 * Exposes a reactive StateFlow for the UI Liquid Wave and logs state changes.
 */
class VoiceSession(
    private val sttEngine: SpeechToTextEngine,
    private val ttsEngine: TextToSpeechEngine
) {

    private val _state = MutableStateFlow(VoiceSessionState.IDLE)
    val state: StateFlow<VoiceSessionState> = _state.asStateFlow()

    private val listeners = mutableListOf<(VoiceSessionState) -> Unit>()

    fun addStateListener(listener: (VoiceSessionState) -> Unit) {
        listeners.add(listener)
    }

    fun removeStateListener(listener: (VoiceSessionState) -> Unit) {
        listeners.remove(listener)
    }

    fun transitionTo(newState: VoiceSessionState, reason: String = "") {
        val oldState = _state.value
        if (oldState == newState) return

        VoiceLogger.voice("VoiceSession State: $oldState ➔ $newState ${if (reason.isNotBlank()) "($reason)" else ""}")
        _state.value = newState
        listeners.forEach { it(newState) }
    }

    /**
     * Starts listening to user voice.
     * If ALONE is currently speaking, interrupts TTS immediately.
     */
    fun startListening(
        onResult: (String) -> Unit,
        onPartialResult: ((String) -> Unit)? = null,
        onRmsChanged: ((Float) -> Unit)? = null,
        onError: (String) -> Unit
    ) {
        // Interruption: if assistant is speaking, halt TTS
        if (ttsEngine.isSpeaking || _state.value == VoiceSessionState.SPEAKING) {
            VoiceLogger.voice("User interrupted assistant speech. Halting TTS.")
            ttsEngine.stop()
        }

        transitionTo(VoiceSessionState.LISTENING, "User input started")

        sttEngine.startListening(
            onResult = { transcript ->
                transitionTo(VoiceSessionState.TRANSCRIBING, "Audio captured")
                onResult(transcript)
            },
            onPartialResult = onPartialResult,
            onRmsChanged = onRmsChanged,
            onError = { error ->
                transitionTo(VoiceSessionState.ERROR, "STT error: $error")
                onError(error)
            }
        )
    }

    fun stopListening() {
        sttEngine.stopListening()
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        sttEngine.cancel()
        transitionTo(VoiceSessionState.SPEAKING, "Response speech")
        ttsEngine.speak(text) {
            transitionTo(VoiceSessionState.IDLE, "Speech completed")
            onDone?.invoke()
        }
    }

    fun cancel() {
        VoiceLogger.voice("Cancelling active voice session.")
        sttEngine.cancel()
        ttsEngine.stop()
        transitionTo(VoiceSessionState.IDLE, "Session cancelled")
    }

    fun release() {
        cancel()
        sttEngine.release()
        ttsEngine.release()
        listeners.clear()
    }
}
