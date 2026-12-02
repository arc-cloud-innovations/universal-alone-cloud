package com.alone.control.verification

import android.util.Log
import com.alone.control.observation.ScreenObserver
import com.alone.control.observation.UIElement
import com.alone.control.observation.UIState

class ActionVerifier(
    private val observer: ScreenObserver
) {
    companion object {
        private const val TAG = "ActionVerifier"
    }

    fun verifyForegroundApp(expectedPackage: String): Boolean {
        val state = observer.observeCurrentState()
        val match = state.packageName.equals(expectedPackage, ignoreCase = true)
        Log.d(TAG, "verifyForegroundApp: expected=$expectedPackage, actual=${state.packageName}, result=$match")
        return match
    }

    suspend fun verifyElementPresent(
        semanticQuery: String,
        timeoutMs: Long = 8000L
    ): UIElement? {
        val element = observer.waitForElement(semanticQuery, timeoutMs)
        Log.d(TAG, "verifyElementPresent: query='$semanticQuery', found=${element != null}")
        return element
    }

    fun verifyElementContainsText(element: UIElement?, expectedText: String): Boolean {
        if (element == null) return false
        val textMatch = element.text?.contains(expectedText, ignoreCase = true) == true
        val descMatch = element.contentDescription?.contains(expectedText, ignoreCase = true) == true
        return textMatch || descMatch
    }

    suspend fun verifySearchResults(
        query: String,
        timeoutMs: Long = 10000L
    ): Boolean {
        val state = observer.waitForCondition(timeoutMs) { s ->
            // Search results are verified if any element text or description mentions the query or result indicators
            s.elements.any { el ->
                val txt = el.text ?: ""
                val desc = el.contentDescription ?: ""
                txt.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true)
            }
        }
        val verified = state != null
        Log.d(TAG, "verifySearchResults for '$query': $verified")
        return verified
    }

    fun verifyPlayerActive(state: UIState): Boolean {
        // Player is active if there is a play/pause button, player controls overlay, or watch screen container
        return state.elements.any { el ->
            val desc = el.contentDescription?.lowercase() ?: ""
            val id = el.id?.lowercase() ?: ""
            desc.contains("pause") ||
                    desc.contains("play video") ||
                    desc.contains("player") ||
                    id.contains("player") ||
                    id.contains("watch") ||
                    id.contains("video_view")
        }
    }
}
