package com.alone.naturallanguage

import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.UserIntent
import com.alone.voice.VoiceLogger

/**
 * Manages conversational context, active app memory, and reference resolution.
 */
class ContextManager(
    val context: ConversationContext = ConversationContext()
) {

    fun updateCurrentApp(appName: String?, packageName: String? = null) {
        if (!appName.isNullOrBlank() && appName != "System") {
            VoiceLogger.context("Updating current active app: $appName ($packageName)")
            context.currentApp = appName
            context.currentScreenPackage = packageName
            context.importantEntities["application"] = appName
        }
    }

    fun updateSearchResults(results: List<String>) {
        if (results.isNotEmpty()) {
            VoiceLogger.context("Recording ${results.size} search results into context.")
            context.recentSearchResults.clear()
            context.recentSearchResults.addAll(results)
        }
    }

    fun recordAction(actionDescription: String) {
        VoiceLogger.context("Recording action: $actionDescription")
        context.previousActions.add(actionDescription)
        if (context.previousActions.size > 10) {
            context.previousActions.removeAt(0)
        }
    }

    fun resolveFollowUp(rawQuery: String): String? {
        val resolved = context.resolveReference(rawQuery)
        if (resolved != null) {
            VoiceLogger.context("Resolved reference \"$rawQuery\" ➔ \"$resolved\"")
        }
        return resolved
    }
}
