package com.alone.vision

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.UUID

/**
 * Traverses Android AccessibilityNodeInfo hierarchy and converts into clean UIElement models (Sections 6 & 7).
 */
object UIHierarchyReader {

    fun readHierarchy(rootNode: AccessibilityNodeInfo?): List<UIElement> {
        val elements = mutableListOf<UIElement>()
        if (rootNode == null) return elements

        parseNodeRecursively(rootNode, elements)
        return elements
    }

    private fun parseNodeRecursively(node: AccessibilityNodeInfo, list: MutableList<UIElement>) {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        // Ignore zero-size or completely off-screen nodes
        if (bounds.width() > 0 && bounds.height() > 0) {
            val isSensitive = ScreenPrivacyManager.isSensitiveNode(node)
            val text = if (isSensitive) "[REDACTED]" else node.text?.toString()?.trim()
            val desc = if (isSensitive) "[REDACTED]" else node.contentDescription?.toString()?.trim()
            val className = node.className?.toString() ?: ""
            val resId = node.viewIdResourceName

            val type = inferType(className, node.isClickable, node.isEditable, resId)

            val hasContent = !text.isNullOrEmpty() || !desc.isNullOrEmpty()
            val isInteractive = node.isClickable || node.isEditable || node.isScrollable

            if (hasContent || isInteractive || type in listOf("button", "input", "switch", "checkbox")) {
                list.add(
                    UIElement(
                        id = "elem_${UUID.randomUUID().toString().take(8)}",
                        type = type,
                        text = text,
                        contentDescription = desc,
                        resourceId = resId,
                        bounds = bounds,
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        enabled = node.isEnabled,
                        selected = node.isSelected,
                        focused = node.isFocused,
                        scrollable = node.isScrollable,
                        confidence = 1.0f
                    )
                )
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            parseNodeRecursively(child, list)
        }
    }

    private fun inferType(className: String, clickable: Boolean, editable: Boolean, resId: String?): String {
        val cn = className.lowercase()
        val res = resId?.lowercase() ?: ""

        return when {
            editable || cn.contains("edittext") -> "input"
            cn.contains("checkbox") -> "checkbox"
            cn.contains("radiobutton") -> "radio"
            cn.contains("switch") || cn.contains("toggle") -> "switch"
            cn.contains("button") || res.contains("btn") -> "button"
            cn.contains("image") -> if (res.contains("icon") || cn.contains("icon")) "icon" else "image"
            cn.contains("recyclerview") || cn.contains("listview") -> "list"
            cn.contains("dialog") -> "dialog"
            clickable -> "button"
            cn.contains("textview") -> "text"
            else -> "unknown"
        }
    }
}
