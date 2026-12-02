package com.alone.control.android

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.accessibility.AloneAccessibilityService
import com.alone.control.observation.UIElement

class AccessibilityController {

    companion object {
        private const val TAG = "AccessibilityController"
    }

    private val service: AloneAccessibilityService?
        get() = AloneAccessibilityService.instance

    fun isServiceAvailable(): Boolean = service != null

    fun getCurrentPackage(): String? {
        val s = service ?: return null
        val fg = s.currentForegroundPackage
        if (fg.isNotBlank() && !fg.contains("com.alone")) return fg
        return s.getActiveWindowRoot()?.packageName?.toString() ?: s.rootInActiveWindow?.packageName?.toString()
    }

    fun getCurrentActivity(): String? = service?.currentActivityName

    fun getActiveWindowRoot(): AccessibilityNodeInfo? = service?.getActiveWindowRoot()

    fun getVisibleElements(): List<UIElement> {
        val s = service ?: return emptyList()
        val root = s.getActiveWindowRoot() ?: return emptyList()
        val elements = mutableListOf<UIElement>()
        traverseNode(root, elements)
        return elements
    }

    private fun traverseNode(node: AccessibilityNodeInfo?, list: MutableList<UIElement>) {
        if (node == null) return
        val packageName = node.packageName?.toString()
        if (packageName != null && packageName.contains("com.alone")) {
            return
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)

        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        val id = node.viewIdResourceName
        val className = node.className?.toString()

        val hasContent = !text.isNullOrEmpty() || !desc.isNullOrEmpty()
        val isInteractive = node.isClickable || node.isEditable || node.isScrollable

        if (hasContent || isInteractive) {
            list.add(
                UIElement(
                    id = id,
                    text = text,
                    contentDescription = desc,
                    className = className,
                    packageName = packageName,
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    enabled = node.isEnabled,
                    selected = node.isSelected,
                    bounds = rect
                )
            )
        }

        for (i in 0 until node.childCount) {
            traverseNode(node.getChild(i), list)
        }
    }

    fun clickElement(element: UIElement): Boolean {
        val s = service ?: return false
        // 1. Try finding by ID
        if (!element.id.isNullOrBlank()) {
            val node = s.findNodeById(element.id)
            if (node != null && s.clickNode(node)) return true
        }

        // 2. Try finding by exact text or description
        if (!element.text.isNullOrBlank()) {
            val node = s.findNodeByText(element.text, partialMatch = false)
            if (node != null && s.clickNode(node)) return true
        }
        if (!element.contentDescription.isNullOrBlank()) {
            val node = s.findNodeByDescription(element.contentDescription)
            if (node != null && s.clickNode(node)) return true
        }

        // 3. Fallback: coordinate click if bounds available
        val b = element.bounds
        if (b != null && !b.isEmpty) {
            Log.d(TAG, "Falling back to coordinate tap at center of bounds: ${b.centerX()}, ${b.centerY()}")
            return s.dispatchTap(b.centerX().toFloat(), b.centerY().toFloat())
        }

        return false
    }

    fun clickByText(text: String, partialMatch: Boolean = true): Boolean {
        return service?.clickByText(text, partialMatch) ?: false
    }

    fun clickById(resId: String): Boolean {
        return service?.clickById(resId) ?: false
    }

    fun clickByDescription(desc: String): Boolean {
        val s = service ?: return false
        val node = s.findNodeByDescription(desc) ?: return false
        return s.clickNode(node)
    }

    fun clickNode(node: AccessibilityNodeInfo): Boolean {
        return service?.clickNode(node) ?: false
    }

    fun inputText(text: String, targetFieldHintOrId: String? = null): Boolean {
        return service?.typeText(text, targetFieldHintOrId) ?: false
    }

    fun setNodeText(node: AccessibilityNodeInfo, text: String): Boolean {
        return service?.setTextOnNode(node, text) ?: false
    }

    fun scroll(forward: Boolean = true): Boolean {
        return service?.scroll(forward) ?: false
    }

    fun goBack(): Boolean = service?.navigateBack() ?: false

    fun goHome(): Boolean = service?.navigateHome() ?: false

    fun openRecents(): Boolean = service?.openRecents() ?: false

    fun performTap(x: Float, y: Float): Boolean {
        return service?.dispatchTap(x, y) ?: false
    }

    fun findNodeById(id: String): AccessibilityNodeInfo? = service?.findNodeById(id)

    fun findNodeByText(text: String, partialMatch: Boolean = true): AccessibilityNodeInfo? =
        service?.findNodeByText(text, partialMatch)

    fun findNodeByDescription(desc: String): AccessibilityNodeInfo? =
        service?.findNodeByDescription(desc)

    fun findFirstClickableNode(className: String? = null): AccessibilityNodeInfo? =
        service?.findFirstClickableNode(className)
}
