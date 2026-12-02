package com.alone.control.agents.youtube

import android.util.Log
import com.alone.control.observation.ScreenObserver
import com.alone.control.observation.UIElement
import com.alone.control.observation.UIState

class YouTubeObserver(
    private val observer: ScreenObserver
) {
    companion object {
        private const val TAG = "YouTubeObserver"
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"

        val SEARCH_BUTTON_IDS = listOf(
            "menu_item_view",
            "menu_item_search",
            "menu_item_0",
            "menu_item_1",
            "menu_item_2",
            "search_button",
            "action_search",
            "search_btn",
            "search"
        )
        val SEARCH_BUTTON_DESCRIPTIONS = listOf(
            "Search",
            "Search YouTube",
            "Search videos"
        )
    }

    fun observeState(): UIState = observer.observeCurrentState()

    fun isYouTubeInForeground(): Boolean {
        val current = observer.observeCurrentState().packageName
        return current != null && current.equals(YOUTUBE_PACKAGE, ignoreCase = true)
    }

    private fun isAloneElement(el: UIElement): Boolean {
        val pkg = el.packageName ?: ""
        val id = el.id ?: ""
        val text = el.text ?: ""
        val desc = el.contentDescription ?: ""
        return pkg.contains("com.alone") ||
                id.contains("com.alone") ||
                id.contains("alone") ||
                id.contains("btnExitOverlay") ||
                id.contains("overlay") ||
                text.contains("ALONE CHATBOT", ignoreCase = true) ||
                desc.contains("ALONE", ignoreCase = true)
    }

    /**
     * Checks if YouTube is currently showing the Shorts feed or Shorts player.
     */
    fun isShortsActive(state: UIState): Boolean {
        val hasShortsText = state.elements.any {
            !isAloneElement(it) && (
                it.text?.equals("Shorts", ignoreCase = true) == true ||
                it.contentDescription?.equals("Shorts", ignoreCase = true) == true ||
                it.contentDescription?.contains("Remix this Short", ignoreCase = true) == true ||
                it.contentDescription?.contains("Remix", ignoreCase = true) == true
            )
        }
        val hasShortsId = state.elements.any {
            !isAloneElement(it) && (
                it.id?.contains("reel", ignoreCase = true) == true ||
                it.id?.contains("shorts", ignoreCase = true) == true
            )
        }
        return hasShortsText || hasShortsId
    }

    /**
     * Finds the 'Home' navigation tab in the bottom bar to exit Shorts or return to Home.
     */
    fun findHomeTab(state: UIState): UIElement? {
        val byDesc = state.elements.firstOrNull {
            !isAloneElement(it) && it.contentDescription?.equals("Home", ignoreCase = true) == true
        }
        if (byDesc != null) return byDesc

        val byText = state.elements.firstOrNull {
            !isAloneElement(it) && it.text?.equals("Home", ignoreCase = true) == true
        }
        if (byText != null) return byText

        return state.elements.firstOrNull {
            !isAloneElement(it) && (it.contentDescription?.contains("Home", ignoreCase = true) == true ||
                    it.id?.contains("pivot_bar_home", ignoreCase = true) == true)
        }
    }

    /**
     * Finds a back button or navigate up arrow.
     */
    fun findBackButton(state: UIState): UIElement? {
        return state.elements.firstOrNull {
            !isAloneElement(it) && (
                it.contentDescription?.contains("Navigate up", ignoreCase = true) == true ||
                it.contentDescription?.contains("Back", ignoreCase = true) == true ||
                it.id?.contains("back_button", ignoreCase = true) == true
            )
        }
    }

    /**
     * Finds any popup or overlay dismiss buttons (e.g. tooltip "Close", "Dismiss", "Got it") strictly from YouTube.
     */
    fun findDismissOrCloseButton(state: UIState): UIElement? {
        return state.elements.firstOrNull {
            !isAloneElement(it) && (it.packageName.isNullOrBlank() || it.packageName.contains("youtube")) && (
                it.text?.equals("Close", ignoreCase = true) == true ||
                it.contentDescription?.equals("Close", ignoreCase = true) == true ||
                it.text?.equals("Dismiss", ignoreCase = true) == true ||
                it.text?.equals("Not now", ignoreCase = true) == true ||
                it.text?.equals("Skip", ignoreCase = true) == true ||
                it.text?.equals("Got it", ignoreCase = true) == true
            )
        }
    }

    /**
     * Adaptive locator for Search Button:
     * Priority 1: Resource ID (including menu_item_view, search_button, etc.)
     * Priority 2: Exact content description match ("Search", "Search YouTube", etc. excluding voice)
     * Priority 3: Partial content description match
     * Priority 4: Visible text
     * Priority 5: Fallback search icon/element
     */
    fun findSearchButton(state: UIState): UIElement? {
        // Priority 1: Resource ID
        for (id in SEARCH_BUTTON_IDS) {
            val el = state.findElementById(id)
            if (el != null && !isAloneElement(el)) {
                // Ensure it's not a voice search item
                if (el.contentDescription?.contains("voice", ignoreCase = true) != true) {
                    Log.d(TAG, "Search button found by ID: $id")
                    return el
                }
            }
        }

        // Priority 2: Exact content description (does not strictly demand clickable flag on leaf node)
        for (desc in SEARCH_BUTTON_DESCRIPTIONS) {
            val el = state.elements.firstOrNull {
                !isAloneElement(it) && it.contentDescription?.equals(desc, ignoreCase = true) == true
            }
            if (el != null) {
                Log.d(TAG, "Search button found by exact description: $desc")
                return el
            }
        }

        // Priority 3: Partial content description (excluding voice search)
        for (desc in SEARCH_BUTTON_DESCRIPTIONS) {
            val el = state.elements.firstOrNull {
                !isAloneElement(it) && it.contentDescription?.contains(desc, ignoreCase = true) == true &&
                        it.contentDescription?.contains("voice", ignoreCase = true) != true
            }
            if (el != null) {
                Log.d(TAG, "Search button found by partial description: $desc (${el.contentDescription})")
                return el
            }
        }

        // Priority 4: Text
        val byText = state.elements.firstOrNull {
            !isAloneElement(it) && it.text?.equals("Search", ignoreCase = true) == true &&
                    it.contentDescription?.contains("voice", ignoreCase = true) != true
        }
        if (byText != null) {
            Log.d(TAG, "Search button found by text: Search")
            return byText
        }

        // Priority 5: Any element with 'search' in id/description (excluding voice)
        val fallback = state.elements.firstOrNull {
            !isAloneElement(it) &&
                    it.contentDescription?.contains("voice", ignoreCase = true) != true &&
                    (it.contentDescription?.contains("search", ignoreCase = true) == true ||
                            it.id?.contains("search", ignoreCase = true) == true)
        }
        if (fallback != null) {
            Log.d(TAG, "Search button found by fallback: ${fallback.contentDescription ?: fallback.id}")
            return fallback
        }

        return null
    }

    /**
     * Adaptive locator for Search Input Field:
     * Priority 1: Resource ID
     * Priority 2: Editable node or EditText class
     * Priority 3: Content description
     */
    fun findSearchInput(state: UIState): UIElement? {
        // Priority 1: Resource ID
        val byId = state.findElementById("search_edit_text") ?: state.findElementById("search_src_text")
        if (byId != null && !isAloneElement(byId)) return byId

        // Priority 2: First editable element
        val editable = state.elements.firstOrNull { !isAloneElement(it) && it.editable }
        if (editable != null) return editable

        // Priority 3: Class name contains EditText
        val byClass = state.elements.firstOrNull { !isAloneElement(it) && it.className?.contains("EditText", ignoreCase = true) == true }
        if (byClass != null) return byClass

        // Priority 4: Semantic description
        return state.elements.firstOrNull { !isAloneElement(it) && (it.contentDescription?.contains("Search YouTube", ignoreCase = true) == true || it.text?.contains("Search YouTube", ignoreCase = true) == true) }
    }

    /**
     * Adaptive locator for Video Results:
     * Priority 1: Playable/clickable video node with duration or view count in description
     * Priority 2: Video-related content description (e.g. contains 'minutes', 'seconds', 'views', 'hours')
     * Priority 3: First interactive result item below the header
     */
    fun findVideoResults(state: UIState): List<UIElement> {
        val candidates = mutableListOf<UIElement>()

        for (el in state.elements) {
            val desc = el.contentDescription ?: ""
            val txt = el.text ?: ""
            val isClickable = el.clickable

            // Skip top navigation / search bar elements
            if (desc.contains("Search", ignoreCase = true) && !desc.contains("views", ignoreCase = true)) continue
            if (desc.contains("Account", ignoreCase = true) || desc.contains("Cast", ignoreCase = true)) continue
            if (desc.contains("Filter", ignoreCase = true)) continue

            // A video item in YouTube typically has duration (e.g. "minutes", "seconds") or "views" or "ago"
            val hasVideoIndicators = desc.contains("views", ignoreCase = true) ||
                    desc.contains("minute", ignoreCase = true) ||
                    desc.contains("second", ignoreCase = true) ||
                    desc.contains("hour", ignoreCase = true) ||
                    desc.contains("ago", ignoreCase = true) ||
                    desc.contains("watching", ignoreCase = true)

            if (hasVideoIndicators || (isClickable && txt.isNotBlank())) {
                candidates.add(el)
            }
        }

        // If no strict video indicator matched, find all clickable elements in main body
        if (candidates.isEmpty()) {
            val clickables = state.elements.filter {
                (it.clickable || it.bounds != null) &&
                        (!it.text.isNullOrBlank() || !it.contentDescription.isNullOrBlank())
            }
            return clickables
        }

        return candidates
    }

    /**
     * Adaptive locator for Active Video Player:
     * Checks for player controls: Pause button, Play button, Fullscreen button, Watch view
     */
    fun isPlayerActive(state: UIState): Boolean {
        for (el in state.elements) {
            val desc = el.contentDescription?.lowercase() ?: ""
            val id = el.id?.lowercase() ?: ""
            val cls = el.className?.lowercase() ?: ""

            if (desc.contains("pause") ||
                desc.contains("play video") ||
                desc.contains("player menu") ||
                desc.contains("collapse") ||
                desc.contains("seek") ||
                desc.contains("seconds of") ||
                cls.contains("seekbar") ||
                id.contains("watch_player") ||
                id.contains("player_view") ||
                id.contains("movie_player") ||
                id.contains("reel_time_bar")
            ) {
                return true
            }
        }
        return false
    }
}
