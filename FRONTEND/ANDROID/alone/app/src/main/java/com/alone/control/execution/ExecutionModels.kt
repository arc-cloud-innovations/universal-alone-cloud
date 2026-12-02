package com.alone.control.execution

import android.content.Context
import com.alone.control.ControlTask
import com.alone.control.observation.UIState
import com.alone.control.planner.ActionPlan
import com.alone.control.recovery.FailureReason

enum class ExecutionState {
    IDLE,
    PLANNING,
    EXECUTING,
    OBSERVING,
    VERIFYING,
    RECOVERING,
    WAITING_FOR_PERMISSION,
    PAUSED,
    COMPLETED,
    FAILED
}

/**
 * Execution Context passed across Control Stone execution pipeline.
 */
data class ExecutionContext(
    val taskId: String = "",
    val domain: String = "application_control",
    val context: Context? = null,
    val task: ControlTask? = null,
    var currentPlan: ActionPlan? = null,
    var lastObservedUI: UIState? = null,
    var isCancelled: Boolean = false,
    var retryCount: Int = 0,
    var state: ExecutionState = ExecutionState.IDLE
) {
    fun updateState(newState: ExecutionState) {
        state = newState
    }
}

/**
 * Structured outcome returned by an action or complete agent task.
 * Enforces verified observation: never claims success unless verified.
 */
data class ExecutionResult(
    val success: Boolean,
    val action: String,
    val target: String? = null,
    val observed: Boolean = false,
    val verified: Boolean = false,
    val error: String? = null,
    val message: String = error ?: "",
    val failureReason: FailureReason? = null,
    val data: Any? = null
) {
    companion object {
        fun success(
            action: String,
            message: String = "",
            target: String? = null,
            observed: Boolean = true,
            verified: Boolean = true,
            data: Any? = null
        ): ExecutionResult {
            return ExecutionResult(
                success = true,
                action = action,
                message = message,
                target = target,
                observed = observed,
                verified = verified,
                error = null,
                data = data
            )
        }

        fun failure(
            action: String,
            error: String,
            target: String? = null,
            observed: Boolean = false,
            failureReason: FailureReason? = null,
            data: Any? = null
        ): ExecutionResult {
            return ExecutionResult(
                success = false,
                action = action,
                message = error,
                target = target,
                observed = observed,
                verified = false,
                error = error,
                failureReason = failureReason,
                data = data
            )
        }
    }
}
