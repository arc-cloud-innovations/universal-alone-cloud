package com.alone.agent.adapter

import com.alone.agent.screen.ScreenState
import com.alone.agent.screen.SearchCandidateScorer
import com.alone.agent.screen.UiElement
import java.util.Locale

/**
 * Standard interface for trusted application adapters.
 * Adapters provide optimized element resolution and verification as secondary fallbacks,
 * while the generic search agent remains the primary controller.
 */
interface ApplicationAdapter {
    fun supports(packageName: String): Boolean

    fun findSearchControl(screenState: ScreenState): UiElement?

    fun verifySearchResults(screenState: ScreenState, query: String): Boolean
}

class YouTubeAdapter : ApplicationAdapter {
    override fun supports(packageName: String): Boolean =
        packageName.contains("youtube", ignoreCase = true)

    override fun findSearchControl(screenState: ScreenState): UiElement? {
        return screenState.searchControls.firstOrNull {
            it.contentDescription.equals("Search", ignoreCase = true) ||
            it.contentDescription.contains("Search YouTube", ignoreCase = true) ||
            it.id.contains("menu_item_search") ||
            it.id.contains("search_button")
        } ?: screenState.clickableElements.maxByOrNull { SearchCandidateScorer.scoreSearchControl(it) }
    }

    override fun verifySearchResults(screenState: ScreenState, query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        val hasMediaCards = screenState.clickableElements.any { it.isMediaCard }
        val textMatch = screenState.visibleText.any { it.lowercase(Locale.ROOT).contains(q) } ||
                q.split(" ").filter { it.length > 3 }.any { word ->
                    screenState.visibleText.any { it.lowercase(Locale.ROOT).contains(word) }
                }
        return hasMediaCards || textMatch || screenState.isResultsScreen
    }
}

class ChromeAdapter : ApplicationAdapter {
    override fun supports(packageName: String): Boolean =
        packageName.contains("chrome", ignoreCase = true) || packageName.contains("browser", ignoreCase = true)

    override fun findSearchControl(screenState: ScreenState): UiElement? {
        return screenState.editableFields.firstOrNull {
            it.id.contains("url_bar") || it.id.contains("search_box")
        } ?: screenState.searchControls.firstOrNull()
    }

    override fun verifySearchResults(screenState: ScreenState, query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        return screenState.visibleText.any { it.lowercase(Locale.ROOT).contains(q) } ||
                screenState.visibleText.any { it.contains("google.com/search", ignoreCase = true) }
    }
}

class GoogleMapsAdapter : ApplicationAdapter {
    override fun supports(packageName: String): Boolean =
        packageName.contains("maps", ignoreCase = true)

    override fun findSearchControl(screenState: ScreenState): UiElement? {
        return screenState.searchControls.firstOrNull {
            it.text.contains("Search here", ignoreCase = true) ||
            it.contentDescription.contains("Search", ignoreCase = true) ||
            it.id.contains("search_omnibox")
        } ?: screenState.clickableElements.maxByOrNull { SearchCandidateScorer.scoreSearchControl(it) }
    }

    override fun verifySearchResults(screenState: ScreenState, query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        return screenState.visibleText.any { it.lowercase(Locale.ROOT).contains(q) } ||
                screenState.visibleText.any { it.contains("Directions", ignoreCase = true) }
    }
}

class PlayStoreAdapter : ApplicationAdapter {
    override fun supports(packageName: String): Boolean =
        packageName.contains("vending", ignoreCase = true) || packageName.contains("playstore", ignoreCase = true)

    override fun findSearchControl(screenState: ScreenState): UiElement? {
        return screenState.searchControls.firstOrNull {
            it.text.contains("Search for apps", ignoreCase = true) ||
            it.contentDescription.contains("Search", ignoreCase = true)
        } ?: screenState.clickableElements.maxByOrNull { SearchCandidateScorer.scoreSearchControl(it) }
    }

    override fun verifySearchResults(screenState: ScreenState, query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        return screenState.visibleText.any { it.lowercase(Locale.ROOT).contains(q) } ||
                screenState.clickableElements.any { it.text.contains("Install", ignoreCase = true) }
    }
}

class SpotifyAdapter : ApplicationAdapter {
    override fun supports(packageName: String): Boolean =
        packageName.contains("spotify", ignoreCase = true)

    override fun findSearchControl(screenState: ScreenState): UiElement? {
        return screenState.clickableElements.firstOrNull {
            it.text.equals("Search", ignoreCase = true) ||
            it.contentDescription.equals("Search", ignoreCase = true)
        } ?: screenState.clickableElements.maxByOrNull { SearchCandidateScorer.scoreSearchControl(it) }
    }

    override fun verifySearchResults(screenState: ScreenState, query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        return screenState.visibleText.any { it.lowercase(Locale.ROOT).contains(q) } ||
                screenState.clickableElements.any { it.isMediaCard }
    }
}

object ApplicationAdapterRegistry {
    private val adapters = listOf(
        YouTubeAdapter(),
        ChromeAdapter(),
        GoogleMapsAdapter(),
        PlayStoreAdapter(),
        SpotifyAdapter()
    )

    fun getAdapter(packageName: String): ApplicationAdapter? {
        return adapters.firstOrNull { it.supports(packageName) }
    }
}
