package com.alone.integrations.voice.wake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Production Diagnostics & Health Monitor for ALONE Wake System.
 * Records operational health, latency metrics, false alarm feedback, handoff status,
 * and recovery events without capturing voice audio.
 */
object AloneWakeDiagnosticsManager {

    data class WakeHealthSnapshot(
        val currentState: AloneWakeState = AloneWakeState.DISABLED,
        val activeDetectionPath: String = "NONE",
        val modelVersion: String = "kws-smallcnn-v1.0",
        val isModelReady: Boolean = false,
        val isHardwareDspAvailable: Boolean = false,
        val isPermissionGranted: Boolean = false,
        val totalActivations: Long = 0L,
        val duplicateActivationsRejected: Long = 0L,
        val sttHandoffFailures: Long = 0L,
        val recoveryAttempts: Long = 0L,
        val lastInferenceLatencyMs: Double = 0.0,
        val avgInferenceLatencyMs: Double = 0.0,
        val healthStatus: HealthStatus = HealthStatus.INITIALIZING
    )

    enum class HealthStatus {
        HEALTHY,
        INITIALIZING,
        SOFTWARE_ACTIVE,
        HARDWARE_ACTIVE,
        HARDWARE_UNSUPPORTED,
        PERMISSION_REQUIRED,
        MICROPHONE_BUSY,
        RECOVERY_IN_PROGRESS,
        SERVICE_UNAVAILABLE,
        ERROR
    }

    private val _snapshot = MutableStateFlow(WakeHealthSnapshot())
    val snapshot: StateFlow<WakeHealthSnapshot> = _snapshot.asStateFlow()

    private val recentLatencies = ConcurrentLinkedQueue<Double>()
    private val eventLog = ConcurrentLinkedQueue<String>()

    fun updateState(
        state: AloneWakeState,
        activePath: String? = null,
        isModelReady: Boolean? = null,
        isDspAvailable: Boolean? = null,
        isPermGranted: Boolean? = null
    ) {
        val curr = _snapshot.value
        val nextStatus = when {
            state == AloneWakeState.PERMISSION_REQUIRED -> HealthStatus.PERMISSION_REQUIRED
            state == AloneWakeState.MICROPHONE_BUSY -> HealthStatus.MICROPHONE_BUSY
            state == AloneWakeState.ERROR -> HealthStatus.ERROR
            state == AloneWakeState.HARDWARE_STANDBY -> HealthStatus.HARDWARE_ACTIVE
            state == AloneWakeState.SOFTWARE_STANDBY -> HealthStatus.SOFTWARE_ACTIVE
            else -> HealthStatus.HEALTHY
        }

        _snapshot.value = curr.copy(
            currentState = state,
            activeDetectionPath = activePath ?: curr.activeDetectionPath,
            isModelReady = isModelReady ?: curr.isModelReady,
            isHardwareDspAvailable = isDspAvailable ?: curr.isHardwareDspAvailable,
            isPermissionGranted = isPermGranted ?: curr.isPermissionGranted,
            healthStatus = nextStatus
        )
    }

    fun recordInferenceLatency(latencyMs: Double) {
        recentLatencies.add(latencyMs)
        while (recentLatencies.size > 50) {
            recentLatencies.poll()
        }
        val avg = recentLatencies.average()
        _snapshot.value = _snapshot.value.copy(
            lastInferenceLatencyMs = latencyMs,
            avgInferenceLatencyMs = avg
        )
    }

    fun recordActivation() {
        val curr = _snapshot.value
        _snapshot.value = curr.copy(totalActivations = curr.totalActivations + 1)
        logEvent("Wake activation confirmed")
    }

    fun recordDuplicateRejected() {
        val curr = _snapshot.value
        _snapshot.value = curr.copy(duplicateActivationsRejected = curr.duplicateActivationsRejected + 1)
        logEvent("Duplicate wake rejected")
    }

    fun recordHandoffFailure() {
        val curr = _snapshot.value
        _snapshot.value = curr.copy(sttHandoffFailures = curr.sttHandoffFailures + 1)
        logEvent("STT handoff failure recorded")
    }

    fun recordRecoveryAttempt() {
        val curr = _snapshot.value
        _snapshot.value = curr.copy(
            recoveryAttempts = curr.recoveryAttempts + 1,
            healthStatus = HealthStatus.RECOVERY_IN_PROGRESS
        )
        logEvent("Subsystem recovery initiated")
    }

    fun logEvent(message: String) {
        eventLog.add("[${System.currentTimeMillis()}] $message")
        while (eventLog.size > 100) {
            eventLog.poll()
        }
    }

    fun getRecentLogs(): List<String> = eventLog.toList()
}
