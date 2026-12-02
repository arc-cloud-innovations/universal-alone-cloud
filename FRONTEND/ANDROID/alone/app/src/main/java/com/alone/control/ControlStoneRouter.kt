package com.alone.control

import android.util.Log
import java.util.UUID

class ControlStoneRouter {

    companion object {
        private const val TAG = "ControlStoneRouter"

        private val YOUTUBE_TRIGGER_WORDS = listOf(
            "youtube", "yt"
        )
    }

    /**
     * Determines if a user query is an Android control request that Control Stone should handle.
     */
    fun isControlRequest(query: String, currentAppPkg: String = ""): Boolean {
        val q = query.lowercase().trim()
        val isYouTubeApp = currentAppPkg.contains("youtube", ignoreCase = true)
        val hasYouTube = YOUTUBE_TRIGGER_WORDS.any { q.contains(it) } || isYouTubeApp
        val hasActionVerb = q.contains("open") ||
                q.contains("search") ||
                q.contains("play") ||
                q.contains("find") ||
                q.contains("watch") ||
                q.contains("tap") ||
                q.contains("click")
        return hasYouTube && hasActionVerb
    }

    /**
     * Normalizes a natural language user command into a structured ControlTask.
     */
    fun routeToTask(rawQuery: String, currentAppPkg: String = ""): ControlTask? {
        val q = rawQuery.lowercase()
            .replace("hey alone", "")
            .replace("alone", "")
            .trim()

        val isYouTubeApp = currentAppPkg.contains("youtube", ignoreCase = true)
        if (YOUTUBE_TRIGGER_WORDS.any { q.contains(it) } || isYouTubeApp) {
            return parseYouTubeTask(q, rawQuery)
        }

        return null
    }

    private fun parseYouTubeTask(normalized: String, original: String): ControlTask {
        var query = ""
        var selection = "any"

        if (normalized.contains("first")) {
            selection = "first"
        }

        // Pattern A: "tap on search option and search for the telugu songs" / "tap search and search for X"
        val tapSearchMatch = Regex(
            "(?:tap|click|press)(?:\\s+on)?(?:\\s+the)?\\s+search(?:\\s+option|\\s+button)?(?:\\s+and\\s+|\\s+then\\s+)(?:search(?:\\s+for)?|play)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(original)

        val rawRest = when {
            tapSearchMatch != null -> tapSearchMatch.groupValues[1]
            original.indexOf("result for ", ignoreCase = true) != -1 -> original.substring(original.indexOf("result for ", ignoreCase = true) + 11)
            original.indexOf("search youtube for ", ignoreCase = true) != -1 -> original.substring(original.indexOf("search youtube for ", ignoreCase = true) + 19)
            original.indexOf("search for ", ignoreCase = true) != -1 -> original.substring(original.indexOf("search for ", ignoreCase = true) + 11)
            original.indexOf("search ", ignoreCase = true) != -1 -> {
                val candidate = original.substring(original.indexOf("search ", ignoreCase = true) + 7)
                if (candidate.startsWith("youtube for ", ignoreCase = true)) {
                    candidate.substring(12)
                } else if (candidate.startsWith("youtube ", ignoreCase = true)) {
                    candidate.substring(8)
                } else {
                    candidate
                }
            }
            original.indexOf("find ", ignoreCase = true) != -1 -> original.substring(original.indexOf("find ", ignoreCase = true) + 5)
            original.indexOf("play ", ignoreCase = true) != -1 -> original.substring(original.indexOf("play ", ignoreCase = true) + 5)
            else -> ""
        }

        query = extractQueryFromTail(rawRest)

        // Strip leading "the " e.g. "the telugu songs" -> "telugu songs"
        if (query.startsWith("the ", ignoreCase = true)) {
            query = query.substring(4).trim()
        }

        // Clean up common suffix / noise
        query = query.replace("on youtube", "", ignoreCase = true)
            .replace("in youtube", "", ignoreCase = true)
            .replace("youtube", "", ignoreCase = true)
            .replace("and play any one", "", ignoreCase = true)
            .replace("and play one", "", ignoreCase = true)
            .replace("and play", "", ignoreCase = true)
            .replace("any one", "", ignoreCase = true)
            .replace("one", "", ignoreCase = true)
            .replace("video", "", ignoreCase = true)
            .trim(' ', ',', '.', '"', '\'', ':', ';')

        if (query.isBlank()) {
            query = "AI Introduction"
        }

        Log.i(TAG, "Parsed YouTube query: '$query', selection: '$selection'")

        return ControlTask(
            taskId = UUID.randomUUID().toString(),
            domain = "application_control",
            application = AppTarget(
                name = "YouTube",
                packageName = "com.google.android.youtube"
            ),
            operation = "search_and_play",
            intent = "search_and_play",
            parameters = mapOf(
                "query" to query,
                "selection" to selection
            ),
            requiresObservation = true,
            requiresVerification = true
        )
    }

    private fun extractQueryFromTail(tail: String): String {
        val stopPhrases = listOf(
            " and play any one",
            " and play one",
            " and play",
            " play any one",
            " play one",
            " on youtube",
            " in youtube"
        )
        var result = tail
        for (sp in stopPhrases) {
            val idx = result.indexOf(sp, ignoreCase = true)
            if (idx != -1) {
                result = result.substring(0, idx)
            }
        }
        return result.trim()
    }
}
