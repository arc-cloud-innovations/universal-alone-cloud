package com.alone.screen

import com.alone.voice.VoiceLogger

enum class ScreenType {
    HOME,
    SEARCH_RESULTS,
    MEDIA_PLAYER,
    SETTINGS,
    DIALOG,
    GENERIC
}

data class ScreenAnalysis(
    val type: ScreenType,
    val packageName: String,
    val primaryText: String,
    val detectedActions: List<String>
)

/**
 * Analyzes on-screen elements to determine screen intent and interactive candidates.
 */
class ScreenAnalyzer {

    fun analyze(capture: ScreenCaptureData): ScreenAnalysis {
        val texts = capture.visibleTexts
        val combined = texts.joinToString(" ").lowercase()

        val type = when {
            combined.contains("search results") || combined.contains("results for") || combined.contains("videos") ->
                ScreenType.SEARCH_RESULTS
            combined.contains("now playing") || combined.contains("pause") || combined.contains("subscribe") ->
                ScreenType.MEDIA_PLAYER
            combined.contains("settings") || combined.contains("preferences") ->
                ScreenType.SETTINGS
            texts.isEmpty() -> ScreenType.HOME
            else -> ScreenType.GENERIC
        }

        val detectedActions = mutableListOf<String>()
        if (texts.any { it.contains("search", ignoreCase = true) }) detectedActions.add("search")
        if (texts.any { it.contains("play", ignoreCase = true) }) detectedActions.add("play")
        if (texts.any { it.contains("next", ignoreCase = true) }) detectedActions.add("next")

        VoiceLogger.observe("Screen analyzed as $type with actions: $detectedActions")
        return ScreenAnalysis(
            type = type,
            packageName = capture.packageName,
            primaryText = texts.firstOrNull() ?: "",
            detectedActions = detectedActions
        )
    }
}
