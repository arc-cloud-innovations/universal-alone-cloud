package com.alone.agent.app.youtube

import android.content.Context
import android.content.Intent
import android.util.Log
import com.alone.accessibility.AloneAccessibilityService
import com.alone.actions.ActionResult
import com.alone.agent.app.AppIntelligenceAgent
import kotlinx.coroutines.delay

/**
 * 15.12 Specialized Application Agent for YouTube.
 * Performs in-app search and navigation strictly using semantic accessibility nodes.
 * Never uses fixed screen coordinates or code injection.
 */
class YouTubeAppAgent(
    private val context: Context,
    private val appIntelligenceAgent: AppIntelligenceAgent = AppIntelligenceAgent(context)
) {

    companion object {
        private const val TAG = "YouTubeAppAgent"
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"
    }

    /**
     * Searches YouTube for a specific query string.
     * Example: "Search YouTube for Telugu movies"
     */
    suspend fun searchYouTube(query: String): ActionResult {
        Log.i(TAG, "Initiating YouTube search for: '$query'")

        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            AloneAccessibilityService.openAccessibilitySettings(context)
            return ActionResult(
                success = false,
                action = "YOUTUBE_SEARCH",
                message = "Accessibility service is required for YouTube control. Please enable ALONE in Accessibility settings."
            )
        }

        // 1. Ensure YouTube is in foreground
        if (a11y.currentForegroundPackage != YOUTUBE_PACKAGE) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(YOUTUBE_PACKAGE)
            if (launchIntent == null) {
                return ActionResult(
                    success = false,
                    action = "YOUTUBE_SEARCH",
                    message = "YouTube app is not installed on this device."
                )
            }
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            delay(1500) // Allow UI to transition
        }

        // 2. Find and click Search icon
        val searchClicked = a11y.clickByText("Search", partialMatch = true) ||
                a11y.clickById("com.google.android.youtube:id/menu_item_view") ||
                a11y.clickById("com.google.android.youtube:id/search_edit_text")

        if (searchClicked) {
            delay(800)
        }

        // 3. Type search query into input
        val typed = appIntelligenceAgent.typeIntoEditable(query)
        if (!typed) {
            // Try by ID directly
            val searchInput = a11y.findNodeById("com.google.android.youtube:id/search_edit_text")
                ?: a11y.findFirstEditableNode()
            if (searchInput != null) {
                val args = android.os.Bundle().apply {
                    putCharSequence(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        query
                    )
                }
                searchInput.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }
        }

        delay(600)

        // 4. Submit query or tap matching query / enter
        val submitted = a11y.clickByText(query, partialMatch = true)

        Log.i(TAG, "YouTube search completed for '$query'")
        return ActionResult(
            success = true,
            action = "YOUTUBE_SEARCH",
            message = "Searched YouTube for \"$query\"."
        )
    }
}
