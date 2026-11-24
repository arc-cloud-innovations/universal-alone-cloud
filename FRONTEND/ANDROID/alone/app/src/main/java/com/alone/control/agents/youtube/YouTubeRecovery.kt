package com.alone.control.agents.youtube

import android.util.Log
import com.alone.control.android.AccessibilityController
import com.alone.control.recovery.FailureReason
import com.alone.control.recovery.RecoveryStrategy
import kotlinx.coroutines.delay

class YouTubeRecovery(
    private val accessibilityController: AccessibilityController
) {
    companion object {
        private const val TAG = "YouTubeRecovery"
    }

    suspend fun attemptRecovery(
        failureReason: FailureReason,
        strategy: RecoveryStrategy
    ): Boolean {
        Log.w(TAG, "Attempting YouTube recovery with strategy $strategy for $failureReason")

        return when (strategy) {
            RecoveryStrategy.WAIT -> {
                delay(1500L)
                true
            }
            RecoveryStrategy.REOBSERVE -> {
                delay(500L)
                true
            }
            RecoveryStrategy.BACK -> {
                accessibilityController.goBack()
                delay(1000L)
                true
            }
            RecoveryStrategy.RETRY -> {
                delay(1000L)
                true
            }
            RecoveryStrategy.REOPEN_APP -> {
                accessibilityController.goHome()
                delay(500L)
                false // Reopening should be handled at planner level
            }
            RecoveryStrategy.FAIL, RecoveryStrategy.REPLAN -> {
                false
            }
        }
    }

    fun scrollForMoreResults(): Boolean {
        Log.d(TAG, "Scrolling for more results...")
        return accessibilityController.scroll(forward = true)
    }

    /**
     * Recovers from YouTube Shorts, video player, or dialog overlays back to the main Home screen.
     */
    suspend fun recoverToHome(state: com.alone.control.observation.UIState, youTubeObserver: YouTubeObserver): Boolean {
        Log.i(TAG, "Attempting recovery to YouTube Home screen...")

        // 1. Dismiss any tooltip/dialog blocking the screen (e.g., "Close", "Dismiss", "Got it")
        val dismissBtn = youTubeObserver.findDismissOrCloseButton(state)
        if (dismissBtn != null) {
            Log.d(TAG, "Dismissing overlay dialog/tooltip: ${dismissBtn.text ?: dismissBtn.contentDescription}")
            val clicked = accessibilityController.clickElement(dismissBtn)
            if (!clicked && dismissBtn.bounds != null) {
                accessibilityController.performTap(
                    dismissBtn.bounds.centerX().toFloat(),
                    dismissBtn.bounds.centerY().toFloat()
                )
            }
            delay(500L)
        }

        // 2. Try clicking the "Home" tab on the bottom bar
        val homeTab = youTubeObserver.findHomeTab(state)
        if (homeTab != null) {
            Log.i(TAG, "Clicking 'Home' tab to exit Shorts/player...")
            val clicked = accessibilityController.clickElement(homeTab)
            if (!clicked && homeTab.bounds != null) {
                accessibilityController.performTap(
                    homeTab.bounds.centerX().toFloat(),
                    homeTab.bounds.centerY().toFloat()
                )
            }
            delay(1200L)
            return true
        }

        // 3. Try clicking the top back / navigate up button
        val backBtn = youTubeObserver.findBackButton(state)
        if (backBtn != null) {
            Log.i(TAG, "Clicking back button...")
            val clicked = accessibilityController.clickElement(backBtn)
            if (!clicked && backBtn.bounds != null) {
                accessibilityController.performTap(
                    backBtn.bounds.centerX().toFloat(),
                    backBtn.bounds.centerY().toFloat()
                )
            }
            delay(1000L)
            return true
        }

        // 4. Fallback to system Back
        Log.i(TAG, "Performing system Back to exit current view...")
        accessibilityController.goBack()
        delay(1000L)
        return true
    }
}
