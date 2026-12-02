// [ALONE-AUTOMATION-AGENT] Verified by Antigravity runtime at 2026-11-22 14:03:05
package com.alone.integrations.voice.wake

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Production ALONE Wake Controller (Phase 2).
 *
 * Enforces a strict, authoritative finite state machine:
 * DISABLED -> INITIALIZING -> (PERMISSION_REQUIRED | HARDWARE_UNAVAILABLE | SOFTWARE_STANDBY | HARDWARE_STANDBY)
 * -> WAKE_DETECTED -> ACTIVATING -> LISTENING -> PROCESSING -> RESPONDING -> RETURNING_TO_STANDBY -> STANDBY
 *
 * Guarantees:
 * - Single authoritative state owner.
 * - Single-word detection for "ALONE" (case-insensitive with configurable variants).
 * - Deduplication and suppression within debounce window.
 * - Anti-collision with existing voice session.
 * - Clear separation of Hardware Standby vs. Screen-On Software Standby.
 * - Injectable detection adapter for Phase 3 model integration.
 */
class AloneWakeController(
    private val context: Context? = null,
    private var config: AloneWakeConfig = AloneWakeConfig(),
    private val permissionManager: AloneWakePermissionManager = AloneWakePermissionManager(context),
    var detectionAdapter: AloneWakeDetectionAdapter = TestWakeDetectionAdapter()
) {
    companion object {
        private const val TAG = "AloneWakeController"
    }

    private val _state = MutableStateFlow(AloneWakeState.DISABLED)
    val state: StateFlow<AloneWakeState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<AloneWakeEvent>(replay = 1)
    val events: SharedFlow<AloneWakeEvent> = _events.asSharedFlow()

    private var activationHandler: AloneWakeActivationHandler? = null
    private var sessionCoordinator: AloneWakeSessionCoordinator? = null

    private var lastActivationTimestamp: Long = 0L
    private var activeEventId: String? = null

    val currentState: AloneWakeState
        get() = _state.value

    val isInStandby: Boolean
        get() = _state.value == AloneWakeState.HARDWARE_STANDBY || _state.value == AloneWakeState.SOFTWARE_STANDBY

    init {
        detectionAdapter.setListener { activation ->
            handleDetectionEvent(activation)
        }
    }

    fun setActivationHandler(handler: AloneWakeActivationHandler) {
        this.activationHandler = handler
    }

    fun setSessionCoordinator(coordinator: AloneWakeSessionCoordinator) {
        this.sessionCoordinator = coordinator
    }

    fun updateConfig(newConfig: AloneWakeConfig) {
        this.config = newConfig
        if (!newConfig.isEnabled && _state.value != AloneWakeState.DISABLED) {
            disable()
        } else if (newConfig.isEnabled && _state.value == AloneWakeState.DISABLED) {
            enable()
        }
    }

    /**
     * Initializes the controller and transitions to STANDBY if permissions and hardware allow.
     */
    @Synchronized
    fun enable(): Boolean {
        if (!config.isEnabled) {
            Log.d(TAG, "Cannot enable: wake word is disabled in configuration.")
            return false
        }

        transitionTo(AloneWakeState.INITIALIZING)

        // 1. Audit microphone permissions
        val permissionError = permissionManager.checkAndAuditPermission()
        if (permissionError != null) {
            Log.w(TAG, "Permission audit failed: ${permissionError.message}")
            transitionTo(AloneWakeState.PERMISSION_REQUIRED)
            emitEvent(AloneWakeEvent.ErrorOccurred(permissionError))
            activationHandler?.onWakeError(permissionError)
            return false
        }

        // 2. Determine Standby Mode: Hardware DSP vs Screen-on Software
        val targetStandbyState = if (detectionAdapter.isHardwareSupported()) {
            AloneWakeState.HARDWARE_STANDBY
        } else {
            AloneWakeState.SOFTWARE_STANDBY
        }

        val started = detectionAdapter.startMonitoring()
        if (!started) {
            val err = AloneWakeError.InitializationFailed("Failed to start detection adapter monitoring")
            transitionTo(AloneWakeState.ERROR)
            emitEvent(AloneWakeEvent.ErrorOccurred(err))
            activationHandler?.onWakeError(err)
            return false
        }

        transitionTo(targetStandbyState)
        return true
    }

    /**
     * Disables detection cleanly, stops the adapter, and resets state to DISABLED.
     */
    @Synchronized
    fun disable() {
        Log.i(TAG, "Disabling wake controller.")
        detectionAdapter.stopMonitoring()
        activeEventId = null
        transitionTo(AloneWakeState.DISABLED)
    }

    /**
     * Processes an incoming activation event from the detection adapter.
     */
    @Synchronized
    fun handleDetectionEvent(activation: AloneWakeActivation): Boolean {
        val now = getElapsedRealtime()

        // 1. Validate controller is in a valid standby state
        if (!_state.value.isStandby) {
            val reason = "Rejected: controller is in state ${_state.value} (busy or not in standby)"
            Log.d(TAG, reason)
            emitEvent(AloneWakeEvent.ActivationRejected(reason, activation))
            return false
        }

        // 2. Anti-collision: check if existing voice session is currently active
        sessionCoordinator?.let { coordinator ->
            if (coordinator.isVoiceSessionActive()) {
                val reason = "Rejected: existing ALONE voice session is currently active"
                Log.d(TAG, reason)
                transitionTo(AloneWakeState.MICROPHONE_BUSY)
                val collisionErr = AloneWakeError.SessionCollision(reason)
                emitEvent(AloneWakeEvent.ActivationRejected(reason, activation))
                emitEvent(AloneWakeEvent.ErrorOccurred(collisionErr))
                activationHandler?.onWakeError(collisionErr)
                return false
            }
        }

        // 3. Debounce window check
        if (lastActivationTimestamp > 0L && (now - lastActivationTimestamp) < config.debounceWindowMs) {
            val reason = "Rejected: duplicate detection within ${config.debounceWindowMs}ms window"
            Log.d(TAG, reason)
            emitEvent(AloneWakeEvent.ActivationRejected(reason, activation))
            return false
        }

        // 4. Keyword validation: "ALONE" or configured secondary variants
        val keyword = activation.keyword
        val isMatch = keyword.equals(config.primaryWakeWord, ignoreCase = true) ||
                config.secondaryWakeWords.any { it.equals(keyword, ignoreCase = true) }

        if (!isMatch) {
            val reason = "Rejected: keyword '$keyword' does not match primary '${config.primaryWakeWord}'"
            Log.d(TAG, reason)
            emitEvent(AloneWakeEvent.ActivationRejected(reason, activation))
            return false
        }

        // 5. Successful wake detection transition
        lastActivationTimestamp = now
        activeEventId = activation.eventId
        transitionTo(AloneWakeState.WAKE_DETECTED)
        emitEvent(AloneWakeEvent.ActivationTriggered(activation))

        // 6. Pause wake detection monitoring before microphone handoff
        detectionAdapter.pauseMonitoring()

        // 7. Transition to ACTIVATING and hand off to Session Coordinator / Activation Handler
        transitionTo(AloneWakeState.ACTIVATING)
        return try {
            sessionCoordinator?.startVoiceSession(activation)
            activationHandler?.onWakeActivated(activation)
            transitionTo(AloneWakeState.LISTENING)
            emitEvent(AloneWakeEvent.SessionStarted(activation.eventId))
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error initiating voice session from wake word", e)
            val err = AloneWakeError.InternalError("Failed during activation handoff", e)
            transitionTo(AloneWakeState.ERROR)
            emitEvent(AloneWakeEvent.ErrorOccurred(err))
            activationHandler?.onWakeError(err)
            false
        }
    }

    /**
     * Convenience method for keyword triggers.
     */
    fun onKeywordDetected(keyword: String): Boolean {
        val activation = AloneWakeActivation(
            eventId = "wake-" + getElapsedRealtime(),
            detectedAtMillis = System.currentTimeMillis(),
            source = WakeSource.LOCAL_KEYWORD_SPOTTER,
            keyword = keyword
        )
        return handleDetectionEvent(activation)
    }

    @Synchronized
    fun notifyListening() {
        if (_state.value == AloneWakeState.ACTIVATING || _state.value == AloneWakeState.WAKE_DETECTED) {
            transitionTo(AloneWakeState.LISTENING)
        }
    }

    @Synchronized
    fun notifyProcessing() {
        if (_state.value == AloneWakeState.LISTENING) {
            transitionTo(AloneWakeState.PROCESSING)
        }
    }

    @Synchronized
    fun notifyResponding() {
        if (_state.value == AloneWakeState.PROCESSING || _state.value == AloneWakeState.LISTENING) {
            transitionTo(AloneWakeState.RESPONDING)
        }
    }

    @Synchronized
    fun notifySessionEnded() {
        if (_state.value.isWorking || _state.value == AloneWakeState.MICROPHONE_BUSY) {
            transitionTo(AloneWakeState.RETURNING_TO_STANDBY)
            activeEventId?.let { eventId ->
                emitEvent(AloneWakeEvent.SessionEnded(eventId))
            }
            activeEventId = null

            if (config.isEnabled) {
                // Resume adapter monitoring
                detectionAdapter.resumeMonitoring()
                val targetStandby = if (detectionAdapter.isHardwareSupported()) {
                    AloneWakeState.HARDWARE_STANDBY
                } else {
                    AloneWakeState.SOFTWARE_STANDBY
                }
                transitionTo(targetStandby)
            } else {
                transitionTo(AloneWakeState.DISABLED)
            }
            activationHandler?.onSessionCompleted()
            sessionCoordinator?.onSessionFinished()
        }
    }

    @Synchronized
    fun notifyMicrophoneBusy() {
        if (_state.value.isStandby) {
            detectionAdapter.pauseMonitoring()
            transitionTo(AloneWakeState.MICROPHONE_BUSY)
        }
    }

    @Synchronized
    fun notifyMicrophoneReleased() {
        if (_state.value == AloneWakeState.MICROPHONE_BUSY && config.isEnabled) {
            detectionAdapter.resumeMonitoring()
            val targetStandby = if (detectionAdapter.isHardwareSupported()) {
                AloneWakeState.HARDWARE_STANDBY
            } else {
                AloneWakeState.SOFTWARE_STANDBY
            }
            transitionTo(targetStandby)
        }
    }

    @Synchronized
    fun notifyPermissionRevoked() {
        Log.w(TAG, "Microphone permission was revoked at runtime. Stopping detection.")
        detectionAdapter.stopMonitoring()
        transitionTo(AloneWakeState.PERMISSION_REQUIRED)
        val err = AloneWakeError.PermissionRevoked()
        emitEvent(AloneWakeEvent.ErrorOccurred(err))
        activationHandler?.onWakeError(err)
    }

    private fun transitionTo(newState: AloneWakeState) {
        val oldState = _state.value
        if (oldState == newState) return
        Log.i(TAG, "Wake State Transition: $oldState -> $newState")
        _state.value = newState
        emitEvent(AloneWakeEvent.StateChanged(oldState, newState))
    }

    private fun emitEvent(event: AloneWakeEvent) {
        _events.tryEmit(event)
    }

    private fun getElapsedRealtime(): Long {
        return try {
            SystemClock.elapsedRealtime()
        } catch (_: RuntimeException) {
            System.currentTimeMillis()
        }
    }
}
