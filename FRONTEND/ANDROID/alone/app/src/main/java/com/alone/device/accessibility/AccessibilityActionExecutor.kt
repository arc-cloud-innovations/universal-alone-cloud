package com.alone.device.accessibility

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.accessibility.AloneAccessibilityService

/**
 * Dispatches node clicks, text typing, scrolling, and swiping (Section 10, 12).
 */
class AccessibilityActionExecutor {

    fun clickElement(target: String): Boolean {
        val service = AloneAccessibilityService.instance ?: return false
        val root = service.rootInActiveWindow ?: return false

        val node = findMatchingNode(root, target)
        if (node != null) {
            val clicked = if (node.isClickable) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } else {
                node.parent?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
            }
            return clicked
        }
        return service.clickByText(target)
    }

    fun typeText(text: String, targetField: String? = null): Boolean {
        val service = AloneAccessibilityService.instance ?: return false
        val root = service.rootInActiveWindow ?: return false

        val editable = if (!targetField.isNullOrBlank()) {
            findMatchingNode(root, targetField) ?: findFirstEditable(root)
        } else {
            findFirstEditable(root)
        }

        if (editable != null) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            return editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
        return false
    }

    fun scroll(down: Boolean = true): Boolean {
        val service = AloneAccessibilityService.instance ?: return false
        return service.scroll(forward = down)
    }

    private fun findMatchingNode(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val lower = query.lowercase().trim()
        val textNodes = root.findAccessibilityNodeInfosByText(query)
        if (textNodes.isNotEmpty()) {
            return textNodes.first()
        }
        return searchRecursive(root, lower)
    }

    private fun searchRecursive(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = node.text?.toString()?.lowercase() ?: ""
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val id = node.viewIdResourceName?.lowercase() ?: ""

        if (text.contains(query) || desc.contains(query) || id.contains(query)) {
            return node
        }

        for (i in 0 until node.childCount) {
            val found = searchRecursive(node.getChild(i), query)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }
}
