package com.alone.tools.providers

import android.content.Context
import com.alone.agent.screen.ApplicationSessionMemory
import com.alone.agent.screen.LiveScreenObserver
import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultAction
import com.alone.assistant.results.ResultItem
import com.alone.assistant.results.ResultType

class ScreenAnalysisProvider(private val context: Context) {

    fun analyzeCurrentScreen(userQuery: String = "What is this page about?"): AssistantResult {
        val sessionMemory = ApplicationSessionMemory.instance
        val observer = LiveScreenObserver(context)
        val liveState = observer.captureLiveScreen()

        val appName = if (liveState.appName.isNotBlank() && liveState.appName != "System") {
            liveState.appName
        } else {
            sessionMemory.currentApp
        }

        val screenTitle = if (liveState.screenTitle.isNotBlank()) {
            liveState.screenTitle
        } else {
            sessionMemory.currentScreen
        }

        // Collect readable text elements
        val rawTexts = liveState.elements
            .map { it.text.ifBlank { it.contentDescription } }
            .filter { it.isNotBlank() && it.length > 2 }
            .distinct()

        val screenTextFromAssistant = com.alone.assistant.AssistantManager.instance?.lastScreenText ?: ""
        val assistantTexts = screenTextFromAssistant.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && it.length > 2 }

        val allTexts = (rawTexts + assistantTexts).distinct()

        if (allTexts.isEmpty()) {
            return AssistantResult(
                type = ResultType.WEBPAGE_OR_SUMMARY,
                title = appName,
                summary = "Active screen: $appName",
                content = "No visible readable text found on this screen.",
                source = "Live Screen",
                voiceExplanation = "I see $appName on your screen, but there is no readable text currently visible."
            )
        }

        // Determine title and key points
        val pageTitle = when {
            screenTitle.isNotBlank() && screenTitle != "Home" -> screenTitle
            allTexts.isNotEmpty() -> allTexts.first()
            else -> appName
        }

        val keyPoints = allTexts.drop(1).take(4)
        val items = keyPoints.mapIndexed { idx, pt ->
            ResultItem(
                id = "point_$idx",
                title = pt,
                iconType = "BULLET"
            )
        }

        val summaryContent = StringBuilder()
        summaryContent.append("Screen: $appName").append("\n")
        if (keyPoints.isNotEmpty()) {
            summaryContent.append("Key points:\n")
            keyPoints.forEach { pt ->
                summaryContent.append("• ").append(pt).append("\n")
            }
        }

        val voiceExplanation = if (keyPoints.isNotEmpty()) {
            "This screen in $appName is about $pageTitle. The main points include: ${keyPoints.take(2).joinToString(", and ")}."
        } else {
            "This page is showing $pageTitle in $appName."
        }

        return AssistantResult(
            type = ResultType.WEBPAGE_OR_SUMMARY,
            title = pageTitle,
            summary = "Summary of current screen in $appName",
            content = summaryContent.toString().trim(),
            items = items,
            source = "Live Screen ($appName)",
            voiceExplanation = voiceExplanation,
            actions = listOf(
                ResultAction(id = "READ_MORE", label = "Read More", actionType = "CUSTOM", payload = "READ_ALOUD")
            )
        )
    }
}
