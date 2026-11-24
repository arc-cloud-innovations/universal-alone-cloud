package com.alone.accessibility

import android.view.accessibility.AccessibilityNodeInfo

data class InteractiveElement(
    val text: String,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val className: String
)

/**
 * Traverses Accessibility Node trees to extract and filter interactive UI elements.
 */
class UIElementReader {

    fun findInteractiveElements(root: AccessibilityNodeInfo?): List<InteractiveElement> {
        val elements = mutableListOf<InteractiveElement>()
        if (root == null) return elements

        fun traverse(node: AccessibilityNodeInfo) {
            val text = (node.text ?: node.contentDescription)?.toString()
            if (!text.isNullOrBlank()) {
                elements.add(
                    InteractiveElement(
                        text = text,
                        isClickable = node.isClickable,
                        isEditable = node.isEditable,
                        className = node.className?.toString() ?: ""
                    )
                )
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { traverse(it) }
            }
        }

        traverse(root)
        return elements
    }
}
