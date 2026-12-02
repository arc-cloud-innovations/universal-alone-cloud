package com.alone.vision

import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.accessibility.AloneAccessibilityService

/**
 * Controlled accessibility bridge performing supported UI actions (Section 42).
 */
class AccessibilityBridge(private val service: AloneAccessibilityService?) {

    companion object {
        private const val TAG = "AccessibilityBridge"
    }

    fun readHierarchy(): List<UIElement> {
        val root = service?.getActiveWindowRoot() ?: service?.rootInActiveWindow ?: return emptyList()
        return UIHierarchyReader.readHierarchy(root)
    }

    fun performClick(targetTextOrId: String): Boolean {
        if (service == null) return false
        val node = service.findNodeById(targetTextOrId) ?: service.findNodeByText(targetTextOrId, true)
        return service.clickNode(node)
    }

    fun performSetText(targetFieldIdOrHint: String?, text: String): Boolean {
        if (service == null) return false
        return service.typeText(text, targetFieldIdOrHint)
    }

    fun performScroll(forward: Boolean = true): Boolean {
        if (service == null) return false
        return service.scroll(forward)
    }

    fun performTapAt(x: Float, y: Float): Boolean {
        if (service == null) return false
        return service.dispatchTap(x, y)
    }

    fun performBack(): Boolean {
        if (service == null) return false
        return service.navigateBack()
    }
}
