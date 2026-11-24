package com.alone.control.agents.youtube

import android.util.Log
import com.alone.control.observation.ScreenObserver
import kotlinx.coroutines.delay

class YouTubeVerifier(
    private val observer: ScreenObserver,
    private val youTubeObserver: YouTubeObserver
) {
    companion object {
        private const val TAG = "YouTubeVerifier"
    }

    suspend fun verifyYouTubeForeground(timeoutMs: Long = 10000L): Boolean {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            if (youTubeObserver.isYouTubeInForeground()) {
                Log.d(TAG, "YouTube verified in foreground")
                return true
            }
            delay(500L)
        }
        Log.w(TAG, "Failed to verify YouTube in foreground within ${timeoutMs}ms")
        return false
    }

    suspend fun verifySearchResultsLoaded(query: String, timeoutMs: Long = 12000L): Boolean {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            val state = youTubeObserver.observeState()
            val videos = youTubeObserver.findVideoResults(state)
            if (videos.isNotEmpty()) {
                Log.d(TAG, "Verified search results: found ${videos.size} candidate results")
                return true
            }
            delay(500L)
        }
        Log.w(TAG, "Failed to verify search results for '$query' within ${timeoutMs}ms")
        return false
    }

    suspend fun verifyPlaybackStarted(timeoutMs: Long = 15000L): Boolean {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            val state = youTubeObserver.observeState()
            if (youTubeObserver.isPlayerActive(state)) {
                Log.d(TAG, "Verified playback started (player controls/active video observed)")
                return true
            }
            delay(800L)
        }
        Log.w(TAG, "Failed to verify playback within ${timeoutMs}ms")
        return false
    }
}
