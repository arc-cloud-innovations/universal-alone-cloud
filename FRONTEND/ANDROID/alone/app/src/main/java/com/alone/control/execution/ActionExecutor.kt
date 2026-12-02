package com.alone.control.execution

import android.util.Log
import com.alone.control.android.AccessibilityController
import com.alone.control.android.AndroidAppController
import com.alone.control.observation.ScreenObserver
import com.alone.control.observation.UIElement
import com.alone.control.observation.UIState
import com.alone.control.planner.Action
import com.alone.control.planner.ActionType
import com.alone.control.recovery.FailureReason
import com.alone.control.recovery.RecoveryManager
import com.alone.control.verification.ActionVerifier
import kotlinx.coroutines.delay

class ActionExecutor(
    private val appController: AndroidAppController,
    private val accessibilityController: AccessibilityController,
    private val observer: ScreenObserver,
    private val verifier: ActionVerifier,
    private val recoveryManager: RecoveryManager = RecoveryManager()
) {

    companion object {
        private const val TAG = "ActionExecutor"
    }

    suspend fun executeAction(
        action: Action,
        context: ExecutionContext
    ): ExecutionResult {
        Log.i(TAG, "Executing Action [${action.id}] ${action.type} -> target: ${action.target}")
        context.updateState(ExecutionState.EXECUTING)

        val timeoutMs = action.timeoutMs
        var attempts = 0

        while (true) {
            attempts++
            recoveryManager.recordAttempt(action.id)

            val result = executePrimitive(action, context, timeoutMs)
            if (result.success) {
                Log.i(TAG, "Action [${action.id}] SUCCEEDED (verified=${result.verified})")
                return result
            }

            // Check if we can retry or need recovery
            if (!recoveryManager.canRetry(action.id)) {
                Log.e(TAG, "Action [${action.id}] FAILED after $attempts attempts: ${result.error}")
                return result
            }

            Log.w(TAG, "Action [${action.id}] failed (attempt $attempts). Retrying...")
            delay(1000L)
        }
    }

    private suspend fun executePrimitive(
        action: Action,
        context: ExecutionContext,
        timeoutMs: Long
    ): ExecutionResult {
        return when (action.type) {
            ActionType.OPEN_APPLICATION -> {
                val pkg = action.target
                if (!appController.isAppInstalled(pkg)) {
                    return ExecutionResult(
                        success = false,
                        action = action.type.name,
                        target = pkg,
                        observed = false,
                        verified = false,
                        error = "Application $pkg is not installed on this device",
                        failureReason = FailureReason.APP_NOT_INSTALLED
                    )
                }

                val launched = appController.launchApp(pkg)
                if (!launched) {
                    return ExecutionResult(
                        success = false,
                        action = action.type.name,
                        target = pkg,
                        observed = false,
                        verified = false,
                        error = "Failed to launch application $pkg",
                        failureReason = FailureReason.APP_LAUNCH_FAILED
                    )
                }

                val inForeground = appController.waitForForeground(pkg, timeoutMs)
                ExecutionResult(
                    success = inForeground,
                    action = action.type.name,
                    target = pkg,
                    observed = inForeground,
                    verified = inForeground,
                    error = if (inForeground) null else "App $pkg did not come to foreground within ${timeoutMs}ms",
                    failureReason = if (inForeground) null else FailureReason.TIMEOUT
                )
            }

            ActionType.WAIT_FOR_ELEMENT -> {
                val element = observer.waitForElement(action.target, timeoutMs)
                if (element != null) {
                    ExecutionResult(
                        success = true,
                        action = action.type.name,
                        target = action.target,
                        observed = true,
                        verified = true,
                        data = element
                    )
                } else {
                    ExecutionResult(
                        success = false,
                        action = action.type.name,
                        target = action.target,
                        observed = true,
                        verified = false,
                        error = "Element '${action.target}' not found within ${timeoutMs}ms",
                        failureReason = FailureReason.ELEMENT_NOT_FOUND
                    )
                }
            }

            ActionType.FIND_ELEMENT -> {
                val state = observer.observeCurrentState()
                val element = state.findElementBySemantic(action.target)
                if (element != null) {
                    ExecutionResult(
                        success = true,
                        action = action.type.name,
                        target = action.target,
                        observed = true,
                        verified = true,
                        data = element
                    )
                } else {
                    ExecutionResult(
                        success = false,
                        action = action.type.name,
                        target = action.target,
                        observed = true,
                        verified = false,
                        error = "Element '${action.target}' not found on current screen",
                        failureReason = FailureReason.ELEMENT_NOT_FOUND
                    )
                }
            }

            ActionType.CLICK, ActionType.CLICK_ELEMENT -> {
                val target = action.target
                // Try semantic clicks
                var clicked = accessibilityController.clickById(target)
                if (!clicked) {
                    clicked = accessibilityController.clickByText(target)
                }
                if (!clicked) {
                    clicked = accessibilityController.clickByDescription(target)
                }
                if (!clicked) {
                    // Try finding element in current state
                    val state = observer.observeCurrentState()
                    val elem = state.findElementBySemantic(target)
                    if (elem != null) {
                        clicked = accessibilityController.clickElement(elem)
                    }
                }

                ExecutionResult(
                    success = clicked,
                    action = action.type.name,
                    target = target,
                    observed = true,
                    verified = clicked,
                    error = if (clicked) null else "Could not click element '$target'",
                    failureReason = if (clicked) null else FailureReason.ELEMENT_NOT_FOUND
                )
            }

            ActionType.TYPE_TEXT, ActionType.INPUT_TEXT -> {
                val text = action.parameters["text"] ?: ""
                val targetField = action.target.takeIf { it.isNotBlank() && it != "search_field" }
                val typed = accessibilityController.inputText(text, targetField)
                ExecutionResult(
                    success = typed,
                    action = action.type.name,
                    target = action.target,
                    observed = true,
                    verified = typed,
                    error = if (typed) null else "Could not input text into field '${action.target}'",
                    failureReason = if (typed) null else FailureReason.SEARCH_INPUT_NOT_FOUND
                )
            }

            ActionType.WAIT -> {
                val duration = action.parameters["durationMs"]?.toLongOrNull() ?: 2000L
                delay(duration)
                ExecutionResult(
                    success = true,
                    action = action.type.name,
                    target = duration.toString(),
                    observed = true,
                    verified = true
                )
            }

            ActionType.BACK -> {
                val res = accessibilityController.goBack()
                ExecutionResult(success = res, action = action.type.name, target = "back", observed = true, verified = res)
            }

            ActionType.HOME -> {
                val res = accessibilityController.goHome()
                ExecutionResult(success = res, action = action.type.name, target = "home", observed = true, verified = res)
            }

            ActionType.SCROLL -> {
                val forward = action.parameters["forward"] != "false"
                val res = accessibilityController.scroll(forward)
                ExecutionResult(success = res, action = action.type.name, target = "scroll", observed = true, verified = res)
            }

            ActionType.OBSERVE_SCREEN -> {
                val state = observer.observeCurrentState()
                ExecutionResult(
                    success = true,
                    action = action.type.name,
                    target = "screen",
                    observed = true,
                    verified = true,
                    data = state
                )
            }

            ActionType.VERIFY_STATE -> {
                val expectedPkg = action.parameters["expectedPackage"]
                val ok = if (expectedPkg != null) {
                    verifier.verifyForegroundApp(expectedPkg)
                } else {
                    true
                }
                ExecutionResult(
                    success = ok,
                    action = action.type.name,
                    target = action.target,
                    observed = true,
                    verified = ok,
                    error = if (ok) null else "State verification failed"
                )
            }

            else -> {
                ExecutionResult(
                    success = true,
                    action = action.type.name,
                    target = action.target,
                    observed = true,
                    verified = true
                )
            }
        }
    }
}
