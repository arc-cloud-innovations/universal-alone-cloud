package com.alone.control.recovery

enum class FailureReason {
    APP_NOT_INSTALLED,
    APP_LAUNCH_FAILED,
    ACCESSIBILITY_REQUIRED,
    TIMEOUT,
    ELEMENT_NOT_FOUND,
    SEARCH_NOT_FOUND,
    SEARCH_INPUT_NOT_FOUND,
    SEARCH_FAILED,
    NO_RESULTS,
    RESULT_NOT_FOUND,
    VIDEO_FAILED,
    PLAYBACK_NOT_VERIFIED,
    UI_CHANGED,
    USER_INTERRUPTED,
    PERMISSION_DENIED,
    UNSUPPORTED_OPERATION,
    SECURITY_RESTRICTED,
    UNKNOWN_ERROR
}

enum class RecoveryStrategy {
    REOBSERVE,
    WAIT,
    RETRY,
    BACK,
    REPLAN,
    REOPEN_APP,
    FAIL
}

data class RetryPolicy(
    val maxRetries: Int = 2,
    val initialDelayMs: Long = 1000L,
    val backoffMultiplier: Double = 1.5
)

class RecoveryManager(
    private val retryPolicy: RetryPolicy = RetryPolicy()
) {
    private val retryCounts = mutableMapOf<String, Int>()

    fun getRetryCount(actionId: String): Int = retryCounts.getOrDefault(actionId, 0)

    fun recordAttempt(actionId: String): Int {
        val count = getRetryCount(actionId) + 1
        retryCounts[actionId] = count
        return count
    }

    fun canRetry(actionId: String): Boolean {
        return getRetryCount(actionId) < retryPolicy.maxRetries
    }

    fun reset() {
        retryCounts.clear()
    }

    fun determineStrategy(
        actionId: String,
        failureReason: FailureReason,
        attemptNumber: Int
    ): RecoveryStrategy {
        if (attemptNumber >= retryPolicy.maxRetries) {
            return when (failureReason) {
                FailureReason.SEARCH_INPUT_NOT_FOUND, FailureReason.RESULT_NOT_FOUND -> RecoveryStrategy.BACK
                FailureReason.APP_LAUNCH_FAILED -> RecoveryStrategy.REOPEN_APP
                else -> RecoveryStrategy.FAIL
            }
        }

        return when (failureReason) {
            FailureReason.ELEMENT_NOT_FOUND,
            FailureReason.SEARCH_NOT_FOUND,
            FailureReason.SEARCH_INPUT_NOT_FOUND,
            FailureReason.RESULT_NOT_FOUND -> {
                if (attemptNumber == 0) RecoveryStrategy.WAIT else RecoveryStrategy.REOBSERVE
            }
            FailureReason.NO_RESULTS -> RecoveryStrategy.REPLAN
            FailureReason.TIMEOUT -> RecoveryStrategy.RETRY
            FailureReason.APP_LAUNCH_FAILED -> RecoveryStrategy.REOPEN_APP
            FailureReason.PLAYBACK_NOT_VERIFIED -> RecoveryStrategy.WAIT
            FailureReason.ACCESSIBILITY_REQUIRED,
            FailureReason.APP_NOT_INSTALLED,
            FailureReason.PERMISSION_DENIED,
            FailureReason.UNSUPPORTED_OPERATION -> RecoveryStrategy.FAIL
            else -> RecoveryStrategy.RETRY
        }
    }
}
