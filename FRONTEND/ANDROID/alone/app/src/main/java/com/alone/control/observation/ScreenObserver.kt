package com.alone.control.observation

import android.util.Log
import com.alone.control.android.AccessibilityController
import kotlinx.coroutines.delay

class ScreenObserver(
    private val accessibilityController: AccessibilityController
) {
    companion object {
        private const val TAG = "ScreenObserver"
    }

    fun observeCurrentState(): UIState {
        val currentPackage = accessibilityController.getCurrentPackage()
        val currentActivity = accessibilityController.getCurrentActivity()
        val elements = accessibilityController.getVisibleElements()

        Log.d(TAG, "Observed state: pkg=$currentPackage, activity=$currentActivity, elements=${elements.size}")
        return UIState(
            packageName = currentPackage,
            activityName = currentActivity,
            elements = elements,
            timestamp = System.currentTimeMillis()
        )
    }

    suspend fun waitForCondition(
        timeoutMs: Long = 10000L,
        pollIntervalMs: Long = 500L,
        predicate: (UIState) -> Boolean
    ): UIState? {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            val state = observeCurrentState()
            if (predicate(state)) {
                return state
            }
            delay(pollIntervalMs)
        }
        return null
    }

    suspend fun waitForElement(
        semanticQuery: String,
        timeoutMs: Long = 8000L,
        pollIntervalMs: Long = 500L
    ): UIElement? {
        val state = waitForCondition(timeoutMs, pollIntervalMs) { s ->
            s.findElementBySemantic(semanticQuery) != null
        }
        return state?.findElementBySemantic(semanticQuery)
    }
}
