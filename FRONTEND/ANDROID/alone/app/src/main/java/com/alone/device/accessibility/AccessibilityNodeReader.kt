package com.alone.device.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.device.AloneUIElement

/**
 * Traverses Android's Accessibility hierarchy and extracts semantic AloneUIElements (Section 10, 11).
 */
class AccessibilityNodeReader {

    fun readTree(root: AccessibilityNodeInfo?): List<AloneUIElement> {
        val elements = mutableListOf<AloneUIElement>()
        if (root == null) return elements
        traverse(root, elements)
        return elements
    }

    private fun traverse(node: AccessibilityNodeInfo?, list: MutableList<AloneUIElement>) {
        if (node == null) return

        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        val id = node.viewIdResourceName
        val className = node.className?.toString()
        val packageName = node.packageName?.toString()

        if (!text.isNullOrEmpty() || !desc.isNullOrEmpty() || node.isClickable || node.isEditable) {
            list.add(
                AloneUIElement(
                    id = id,
                    text = text,
                    contentDescription = desc,
                    className = className,
                    packageName = packageName,
                    resourceId = id,
                    bounds = bounds,
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    enabled = node.isEnabled,
                    selected = node.isSelected,
                    focused = node.isFocused,
                    scrollable = node.isScrollable
                )
            )
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            traverse(child, list)
        }
    }
}
