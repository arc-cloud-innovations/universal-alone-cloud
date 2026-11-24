package com.alone.integrations.voice.wake

import android.os.SystemClock

/**
 * Battery & Resource consumption tracker for wake-word inference and microphone capture.
 */
object AloneBatteryResourceMonitor {

    private var sessionStartTime = 0L
    private var totalMicrophoneCaptureDurationMs = 0L
    private var totalInferenceRuns = 0L

    private fun getElapsedRealtime(): Long {
        return try {
            val v = SystemClock.elapsedRealtime()
            if (v == 0L) System.currentTimeMillis() else v
        } catch (_: Throwable) {
            System.currentTimeMillis()
        }
    }

    @Synchronized
    fun onMicrophoneCaptureStarted() {
        sessionStartTime = getElapsedRealtime()
    }

    @Synchronized
    fun onMicrophoneCaptureStopped() {
        if (sessionStartTime > 0L) {
            val duration = getElapsedRealtime() - sessionStartTime
            totalMicrophoneCaptureDurationMs += duration
            sessionStartTime = 0L
        }
    }

    @Synchronized
    fun recordInferenceExecution(durationMs: Double) {
        totalInferenceRuns++
        AloneWakeDiagnosticsManager.recordInferenceLatency(durationMs)
    }

    fun getMetrics(): ResourceMetrics {
        return ResourceMetrics(
            totalCaptureDurationMs = totalMicrophoneCaptureDurationMs,
            totalInferences = totalInferenceRuns,
            avgLatencyMs = AloneWakeDiagnosticsManager.snapshot.value.avgInferenceLatencyMs
        )
    }

    data class ResourceMetrics(
        val totalCaptureDurationMs: Long,
        val totalInferences: Long,
        val avgLatencyMs: Double
    )
}
