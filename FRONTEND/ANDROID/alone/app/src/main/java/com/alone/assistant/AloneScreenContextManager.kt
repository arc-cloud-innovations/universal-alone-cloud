package com.alone.assistant

import android.app.assist.AssistStructure
import android.graphics.Bitmap
import android.util.Log

data class ScreenContext(
    val packageName: String = "",
    val activityName: String = "",
    val visibleText: String = "",
    val clickableElements: List<String> = emptyList(),
    val editableElements: List<String> = emptyList(),
    val screenshot: Bitmap? = null
)

/**
 * Event-driven Screen Context Manager.
 * Safely extracts visible UI structure and screenshots from VoiceInteractionSession callbacks
 * without continuous background capture or unnecessary battery drain.
 */
class AloneScreenContextManager {

    companion object {
        private const val TAG = "ScreenContextManager"
    }

    @Volatile
    var currentContext: ScreenContext = ScreenContext()
        private set

    fun updateScreenData(extractedText: String, screenshot: Bitmap? = null) {
        val current = currentContext
        currentContext = current.copy(
            visibleText = extractedText.ifBlank { current.visibleText },
            screenshot = screenshot ?: current.screenshot
        )
        Log.d(TAG, "Screen context updated (text len: ${currentContext.visibleText.length}, hasScreenshot: ${currentContext.screenshot != null})")
    }

    fun parseAssistStructure(structure: AssistStructure?): ScreenContext {
        if (structure == null) return currentContext

        val textBuilder = StringBuilder()
        val clickables = mutableListOf<String>()
        val editables = mutableListOf<String>()
        var primaryPkg = ""

        try {
            val windowCount = structure.windowNodeCount
            for (i in 0 until windowCount) {
                val window = structure.getWindowNodeAt(i)
                traverseNode(window.rootViewNode, textBuilder, clickables, editables) { pkg ->
                    if (primaryPkg.isBlank()) primaryPkg = pkg
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error traversing AssistStructure: ${e.message}")
        }

        currentContext = currentContext.copy(
            packageName = primaryPkg,
            visibleText = textBuilder.toString().trim(),
            clickableElements = clickables,
            editableElements = editables
        )
        return currentContext
    }

    private fun traverseNode(
        node: AssistStructure.ViewNode?,
        textBuilder: StringBuilder,
        clickables: MutableList<String>,
        editables: MutableList<String>,
        onPackageFound: (String) -> Unit
    ) {
        if (node == null) return
        if (node.idPackage != null) {
            onPackageFound(node.idPackage ?: "")
        }

        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()

        if (!text.isNullOrBlank()) {
            textBuilder.append(text).append("\n")
        }
        if (!desc.isNullOrBlank() && desc != text) {
            textBuilder.append(desc).append("\n")
        }

        if (node.isClickable) {
            val label = text ?: desc ?: node.idEntry
            if (!label.isNullOrBlank()) {
                clickables.add(label)
            }
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            traverseNode(node.getChildAt(i), textBuilder, clickables, editables, onPackageFound)
        }
    }

    fun clear() {
        currentContext = ScreenContext()
    }
}
