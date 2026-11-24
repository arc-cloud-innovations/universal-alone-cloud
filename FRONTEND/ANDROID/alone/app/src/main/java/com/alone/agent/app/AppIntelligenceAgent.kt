package com.alone.agent.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.accessibility.AloneAccessibilityService

/**
 * 15.1, 15.9 & 15.10 App Intelligence Agent
 * Coordinates live UI understanding, semantic node extraction, and application actions.
 * Operates strictly through AloneAccessibilityService when explicitly enabled by the user.
 *
 * Non-negotiable boundaries:
 * - NO fixed screen coordinates (e.g. click(x, y)).
 * - Strictly semantic node actions: node.performAction(ACTION_CLICK).
 * - Never captures passwords, pin codes, or raw full screens.
 * - Extracts only relevant ScreenContext for intent reasoning.
 */
class AppIntelligenceAgent(private val context: Context) {

    companion object {
        private const val TAG = "AppIntelligenceAgent"
    }

    private val a11yService: AloneAccessibilityService?
        get() = AloneAccessibilityService.instance

    fun isAccessibilityActive(): Boolean = a11yService != null

    fun getCurrentPackage(): String = a11yService?.currentForegroundPackage ?: ""

    fun getCurrentActivity(): String = a11yService?.currentActivityName ?: ""

    /**
     * 15.11 Minimal ScreenContext Extraction
     * Extracts only visible semantic control labels for the current screen,
     * stripping any sensitive or password fields.
     */
    fun extractScreenContext(): ScreenContext? {
        val service = a11yService ?: return null
        val root = service.getActiveWindowRoot() ?: return null

        val controls = mutableListOf<String>()
        traverseSemanticNodes(root, controls)

        val pkg = service.currentForegroundPackage.ifBlank { root.packageName?.toString() ?: "" }
        val screen = service.currentActivityName.ifBlank { "main" }

        return ScreenContext(
            packageName = pkg,
            screen = screen,
            visibleControls = controls.distinct().take(25) // Minimum relevant context
        )
    }

    private fun traverseSemanticNodes(node: AccessibilityNodeInfo?, list: MutableList<String>) {
        if (node == null) return

        // 15.9 Boundary: Never collect passwords or sensitive editable inputs
        if (node.isPassword) return

        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()

        if (!text.isNullOrEmpty() && text.length < 60) {
            list.add(text)
        } else if (!desc.isNullOrEmpty() && desc.length < 60) {
            list.add(desc)
        }

        for (i in 0 until node.childCount) {
            traverseSemanticNodes(node.getChild(i), list)
        }
    }

    /**
     * 15.10 Clicks an element strictly by semantic identifier or text match.
     * Never uses screen coordinates.
     */
    fun clickSemanticControl(label: String): Boolean {
        val service = a11yService ?: run {
            Log.w(TAG, "AccessibilityService is not connected.")
            return false
        }
        val node = service.findNodeByText(label, partialMatch = true) ?:
                   service.findNodeByDescription(label)
        if (node == null) {
            Log.w(TAG, "No semantic node found matching '$label'")
            return false
        }
        return service.clickNode(node)
    }

    /**
     * 15.10 Types text into the currently active or first editable semantic node.
     */
    fun typeIntoEditable(text: String): Boolean {
        val service = a11yService ?: return false
        val node = service.findFirstEditableNode() ?: return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val success = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        Log.i(TAG, "typeIntoEditable ('$text') success: $success")
        return success
    }

    fun scroll(forward: Boolean): Boolean {
        val service = a11yService ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val root = service.getActiveWindowRoot() ?: return false
        return root.performAction(action)
    }
}
