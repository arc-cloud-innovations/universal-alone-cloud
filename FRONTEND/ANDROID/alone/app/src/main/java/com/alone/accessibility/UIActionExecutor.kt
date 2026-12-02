package com.alone.accessibility

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.voice.VoiceLogger

/**
 * Dispatches verified accessibility actions (clicks, text input, scrolling, gestures).
 */
class UIActionExecutor {

    fun clickElementByText(service: AloneAccessibilityService, targetText: String): Boolean {
        VoiceLogger.tool("UIActionExecutor: clicking on \"$targetText\"")
        return service.clickByText(targetText)
    }

    fun enterText(service: AloneAccessibilityService, text: String): Boolean {
        VoiceLogger.tool("UIActionExecutor: entering text \"$text\"")
        val root = service.rootInActiveWindow ?: return false
        val editable = findEditable(root)
        if (editable != null) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            return editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
        return false
    }

    private fun findEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            val found = findEditable(child)
            if (found != null) return found
        }
        return null
    }
}
