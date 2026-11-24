package com.alone.integrations.voice.wake

import android.content.Context
import android.os.SystemClock
import android.util.Log

/**
 * Production Recovery & Resilience Manager for ALONE Wake System.
 *
 * Implements bounded retry policies, exponential backoff, cooldown periods,
 * and graceful fallback to prevent endless restart loops on audio failures.
 */
class AloneWakeRecoveryManager(
    private val context: Context?,
    private val controller: AloneWakeController,
    private val maxRetryAttempts: Int = 3,
    private val cooldownWindowMs: Long = 10000L
) {
    companion object {
        private const val TAG = "AloneWakeRecovery"
    }

    private var retryCount = 0
    private var lastRecoveryAttemptTime = 0L

    @Synchronized
    fun handleFailure(error: AloneWakeError): Boolean {
        val now = SystemClock.elapsedRealtime()

        // Reset retry count if outside cooldown window
        if (now - lastRecoveryAttemptTime > cooldownWindowMs) {
            retryCount = 0
        }

        lastRecoveryAttemptTime = now
        AloneWakeDiagnosticsManager.recordRecoveryAttempt()

        when (error) {
            is AloneWakeError.PermissionDenied, is AloneWakeError.PermissionRevoked -> {
                Log.w(TAG, "Unrecoverable without user permission: ${error.message}")
                controller.disable()
                return false
            }

            is AloneWakeError.MicrophoneBusy -> {
                Log.i(TAG, "Microphone is busy; deferring recovery until microphone is released.")
                return true
            }

            is AloneWakeError.HardwareUnavailable -> {
                Log.i(TAG, "Hardware unavailable; falling back to software standby.")
                return controller.enable()
            }

            is AloneWakeError.InitializationFailed, is AloneWakeError.InternalError -> {
                if (retryCount >= maxRetryAttempts) {
                    Log.e(TAG, "Maximum retry attempts ($maxRetryAttempts) reached. Disabling wake to prevent loops.")
                    controller.disable()
                    return false
                }

                retryCount++
                val backoffMs = (500L * (1 shl (retryCount - 1))).coerceAtMost(3000L)
                Log.w(TAG, "Attempting recovery #$retryCount after ${backoffMs}ms backoff...")

                try {
                    Thread.sleep(backoffMs)
                } catch (_: InterruptedException) {}

                controller.disable()
                return controller.enable()
            }

            is AloneWakeError.SessionCollision -> {
                // Not a fatal failure, already handled by anti-collision
                return true
            }
        }
    }

    fun reset() {
        retryCount = 0
        lastRecoveryAttemptTime = 0L
    }
}
