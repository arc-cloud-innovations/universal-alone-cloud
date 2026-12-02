package com.alone.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

data class UiNodeInfo(
    val text: String?,
    val contentDescription: String?,
    val viewIdResourceName: String?,
    val className: String?,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val bounds: Rect
)

/**
 * Android Accessibility Service integration for ALONE Assistant.
 * Provides system-level actions (Home, Back, Recents, Notifications),
 * screen observation, and UI element interaction (Click, Type, Scroll, Gestures).
 */
class AloneAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AloneA11yService"
        var instance: AloneAccessibilityService? = null
            private set

        /**
         * Checks if AloneAccessibilityService is enabled in Android system settings or active.
         */
        fun isEnabled(context: android.content.Context): Boolean {
            if (instance != null) return true
            val pkg = context.packageName
            val accessibilityEnabled = try {
                android.provider.Settings.Secure.getInt(
                    context.contentResolver,
                    android.provider.Settings.Secure.ACCESSIBILITY_ENABLED
                )
            } catch (e: Exception) {
                0
            }
            if (accessibilityEnabled == 1) {
                val settingValue = android.provider.Settings.Secure.getString(
                    context.contentResolver,
                    android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: ""
                val splitter = android.text.TextUtils.SimpleStringSplitter(':')
                splitter.setString(settingValue)
                while (splitter.hasNext()) {
                    val s = splitter.next()
                    if (s.contains(pkg, ignoreCase = true) && s.contains("AloneAccessibilityService", ignoreCase = true)) {
                        return true
                    }
                }
            }
            return false
        }

        /**
         * Opens the Android Accessibility Settings screen directly.
         */
        fun openAccessibilitySettings(context: android.content.Context) {
            try {
                val intent = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open accessibility settings: ${e.message}")
            }
        }

        /**
         * Opens Application Details Settings (useful on Android 13+ if settings are restricted).
         */
        fun openAppInfoSettings(context: android.content.Context) {
            try {
                val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.fromParts("package", context.packageName, null)
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open app info settings: ${e.message}")
            }
        }

        /**
         * Checks if the target package is categorized as sensitive (Banking, Finance, Payment, Credentials, etc.)
         */
        fun isSensitiveBankingApp(context: android.content.Context, packageName: String): Boolean {
            return com.alone.security.SensitiveAppDetector.getInstance(context).isSensitive(packageName)
        }
    }

    @Volatile
    var currentForegroundPackage: String = ""
        private set

    @Volatile
    var currentActivityName: String = ""
        private set

    private val pageChangeListeners = java.util.concurrent.CopyOnWriteArrayList<(packageName: String, className: String) -> Unit>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var debouncedPageChangeRunnable: Runnable? = null

    private val sensitiveAppDetector by lazy { com.alone.security.SensitiveAppDetector.getInstance(this) }
    private val restrictedModeManager by lazy { com.alone.security.RestrictedModeManager.getInstance(this) }
    private val foregroundAppMonitor by lazy { com.alone.foreground.ForegroundAppMonitor.getInstance(this) }
    private val pauseManager by lazy { com.alone.accessibility.AccessibilityPauseManager.getInstance(this) }
    private val paymentProtectionAgent by lazy { com.alone.security.PaymentProtectionAgent.getInstance(this) }

    fun addPageChangeListener(listener: (packageName: String, className: String) -> Unit) {
        pageChangeListeners.add(listener)
    }

    fun removePageChangeListener(listener: (packageName: String, className: String) -> Unit) {
        pageChangeListeners.remove(listener)
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event != null &&
            event.action == KeyEvent.ACTION_DOWN &&
            event.keyCode == KeyEvent.KEYCODE_VOLUME_UP &&
            com.alone.calling.CallNotificationManager.isCallRinging
        ) {
            Log.i(TAG, "Volume Up pressed during ringing call -> automating call")
            com.alone.calling.CallNotificationManager.onVolumeUpPressed(applicationContext)
            return true
        }
        return super.onKeyEvent(event)
    }

    fun getActiveWindowRoot(): AccessibilityNodeInfo? {
        val currentPkg = currentForegroundPackage
        if (sensitiveAppDetector.isSensitive(currentPkg) || !restrictedModeManager.isScreenReadingAllowed()) {
            Log.w(TAG, "getActiveWindowRoot blocked by SensitiveAppPolicy for active app '$currentPkg'")
            return null
        }
        val root = rootInActiveWindow
        val rootPkg = root?.packageName?.toString() ?: ""
        if (sensitiveAppDetector.isSensitive(rootPkg) || rootPkg.contains("com.alone") || rootPkg == "com.android.systemui") {
            if (sensitiveAppDetector.isSensitive(rootPkg)) return null
        } else if (root != null) {
            return root
        }
        try {
            val winList = windows
            if (!winList.isNullOrEmpty()) {
                val targetPkg = currentForegroundPackage
                if (sensitiveAppDetector.isSensitive(targetPkg)) return null

                // 1. First priority: Window matching target foreground package and not com.alone
                for (win in winList) {
                    val r = win.root ?: continue
                    val p = r.packageName?.toString() ?: ""
                    if (sensitiveAppDetector.isSensitive(p)) continue
                    if (targetPkg.isNotBlank() && p == targetPkg) {
                        return r
                    }
                }
                // 2. Second priority: Any TYPE_APPLICATION window that is not com.alone
                for (win in winList) {
                    if (win.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) {
                        val r = win.root ?: continue
                        val p = r.packageName?.toString() ?: ""
                        if (sensitiveAppDetector.isSensitive(p)) continue
                        if (!p.contains("com.alone") && p != "com.android.systemui") {
                            return r
                        }
                    }
                }
                // 3. Third priority: Any non-alone, non-systemui window
                for (win in winList) {
                    val r = win.root ?: continue
                    val p = r.packageName?.toString() ?: ""
                    if (sensitiveAppDetector.isSensitive(p)) continue
                    if (p.isNotBlank() && !p.contains("com.alone") && p != "com.android.systemui") {
                        return r
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error resolving active app window: ${e.message}")
        }
        return if (rootPkg.contains("com.alone") || rootPkg == "com.android.systemui" || sensitiveAppDetector.isSensitive(rootPkg)) null else root
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "AloneAccessibilityService connected and ready.")

        try {
            AccessibilityStateManager.getInstance(this).onServiceConnected(this)
        } catch (e: Exception) {
            Log.w(TAG, "Error notifying AccessibilityStateManager on connect: ${e.message}")
        }

        try {
            val info = serviceInfo ?: android.accessibilityservice.AccessibilityServiceInfo()
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED
            info.feedbackType = android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.flags = android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            info.notificationTimeout = 200
            this.serviceInfo = info
        } catch (e: Exception) {
            Log.w(TAG, "Error configuring service info dynamically: ${e.message}")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: ""
        val isSystemOverlay = pkg == "com.android.systemui" || pkg == "android" ||
                pkg.contains("com.alone") || pkg.contains("inputmethod")

        // Only update currentForegroundPackage on actual window state changes from real user apps
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg.isNotBlank() && !isSystemOverlay) {
                currentForegroundPackage = pkg
                val cls = event.className?.toString() ?: ""
                if (cls.isNotBlank()) {
                    currentActivityName = cls
                }

                // Notify ForegroundAppMonitor of active transition
                foregroundAppMonitor.onAppTransition(pkg)

                // Sensitive Application Check: Never automate or inspect sensitive apps
                if (sensitiveAppDetector.isSensitive(pkg)) {
                    Log.i(TAG, "Sensitive application detected in foreground ($pkg). Enforcing Restricted Mode.")
                    pauseManager.pauseForSensitiveApp(pkg)
                    return
                } else {
                    pauseManager.resumeFromSensitiveApp()
                }

                // If currently paused, suppress event dispatch
                if (!pauseManager.isActionPermitted()) {
                    return
                }

                // Notify page change listeners only on actual window transitions of allowed user apps
                debouncedPageChangeRunnable?.let { mainHandler.removeCallbacks(it) }
                val task = Runnable {
                    val currentPkg = currentForegroundPackage
                    val currentCls = currentActivityName
                    for (listener in pageChangeListeners) {
                        try {
                            listener(currentPkg, currentCls)
                        } catch (e: Exception) {
                            Log.w(TAG, "Error in page change listener: ${e.message}")
                        }
                    }
                }
                debouncedPageChangeRunnable = task
                mainHandler.postDelayed(task, 350L)
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "AloneAccessibilityService interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        try {
            AccessibilityStateManager.getInstance(this).onServiceDisconnected()
        } catch (e: Exception) {
            Log.w(TAG, "Error notifying AccessibilityStateManager on destroy: ${e.message}")
        }
        Log.i(TAG, "AloneAccessibilityService destroyed.")
    }

    // ==========================================
    // GLOBAL SYSTEM NAVIGATION
    // ==========================================

    fun navigateHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun navigateBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun lockScreen(): Boolean = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
    } else false

    fun takeScreenshot(): Boolean = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
    } else false

    // ==========================================
    // SCREEN HIERARCHY OBSERVATION
    // ==========================================

    fun dumpScreenHierarchy(): List<UiNodeInfo> {
        val results = mutableListOf<UiNodeInfo>()
        val root = getActiveWindowRoot() ?: return results
        traverseAndCollect(root, results)
        return results
    }

    private fun traverseAndCollect(node: AccessibilityNodeInfo?, list: MutableList<UiNodeInfo>) {
        if (node == null) return
        val rect = Rect()
        node.getBoundsInScreen(rect)

        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        val id = node.viewIdResourceName
        val className = node.className?.toString()

        if (!text.isNullOrEmpty() || !desc.isNullOrEmpty() || node.isClickable || node.isEditable) {
            list.add(
                UiNodeInfo(
                    text = text,
                    contentDescription = desc,
                    viewIdResourceName = id,
                    className = className,
                    isClickable = node.isClickable,
                    isEditable = node.isEditable,
                    isScrollable = node.isScrollable,
                    bounds = rect
                )
            )
        }

        for (i in 0 until node.childCount) {
            traverseAndCollect(node.getChild(i), list)
        }
    }

    // ==========================================
    // NODE SEARCH PRIMITIVES
    // ==========================================

    fun findNodeByText(targetText: String, partialMatch: Boolean = true): AccessibilityNodeInfo? {
        val root = getActiveWindowRoot() ?: return null
        return searchNode(root) { node ->
            val text = node.text?.toString() ?: ""
            val desc = node.contentDescription?.toString() ?: ""
            if (partialMatch) {
                text.contains(targetText, ignoreCase = true) || desc.contains(targetText, ignoreCase = true)
            } else {
                text.equals(targetText, ignoreCase = true) || desc.equals(targetText, ignoreCase = true)
            }
        }
    }

    fun findNodeById(targetId: String): AccessibilityNodeInfo? {
        val root = getActiveWindowRoot() ?: return null
        val matched = root.findAccessibilityNodeInfosByViewId(targetId)
        return matched.firstOrNull()
    }

    fun findNodeByDescription(targetDesc: String): AccessibilityNodeInfo? {
        val root = getActiveWindowRoot() ?: return null
        return searchNode(root) { node ->
            val desc = node.contentDescription?.toString() ?: ""
            desc.contains(targetDesc, ignoreCase = true)
        }
    }

    fun findFirstEditableNode(): AccessibilityNodeInfo? {
        val root = getActiveWindowRoot() ?: return null
        return searchNode(root) { node ->
            node.isEditable || (node.className?.toString()?.contains("EditText", ignoreCase = true) == true)
        }
    }

    fun findFirstClickableNode(className: String? = null): AccessibilityNodeInfo? {
        val root = getActiveWindowRoot() ?: return null
        return searchNode(root) { node ->
            if (!node.isClickable) return@searchNode false
            if (className != null) {
                node.className?.toString()?.contains(className, ignoreCase = true) == true
            } else true
        }
    }

    private fun searchNode(
        current: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (current == null) return null
        if (predicate(current)) return current

        for (i in 0 until current.childCount) {
            val match = searchNode(current.getChild(i), predicate)
            if (match != null) return match
        }
        return null
    }

    // ==========================================
    // UI CONTROL ACTIONS
    // ==========================================

    fun clickNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (!paymentProtectionAgent.isAutomationPermitted(currentForegroundPackage)) {
            Log.w(TAG, "clickNode blocked by PaymentProtectionAgent for package '$currentForegroundPackage'")
            return false
        }
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) {
            target = target.parent
        }
        val targetNode = target ?: node
        val result = targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        Log.i(TAG, "clickNode on '${targetNode.text ?: targetNode.contentDescription ?: targetNode.className}' result: $result")
        return result
    }

    fun clickByText(targetText: String, partialMatch: Boolean = true): Boolean {
        val node = findNodeByText(targetText, partialMatch)
        return clickNode(node)
    }

    fun clickById(targetId: String): Boolean {
        val node = findNodeById(targetId)
        return clickNode(node)
    }

    fun setTextOnNode(node: AccessibilityNodeInfo?, text: String): Boolean {
        if (node == null) return false
        if (!paymentProtectionAgent.isAutomationPermitted(currentForegroundPackage)) {
            Log.w(TAG, "setTextOnNode blocked by PaymentProtectionAgent for package '$currentForegroundPackage'")
            return false
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val result = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        Log.i(TAG, "setTextOnNode result: $result (text length: ${text.length})")
        return result
    }

    fun typeText(text: String, targetFieldHintOrId: String? = null): Boolean {
        var node: AccessibilityNodeInfo? = null
        if (!targetFieldHintOrId.isNullOrBlank()) {
            node = findNodeById(targetFieldHintOrId) ?: findNodeByText(targetFieldHintOrId, true)
        }
        if (node == null || !node.isEditable) {
            node = findFirstEditableNode()
        }
        if (node != null) {
            clickNode(node) // Focus the field
            return setTextOnNode(node, text)
        }
        return false
    }

    fun scroll(forward: Boolean = true): Boolean {
        if (!paymentProtectionAgent.isAutomationPermitted(currentForegroundPackage)) {
            Log.w(TAG, "scroll blocked by PaymentProtectionAgent for package '$currentForegroundPackage'")
            return false
        }
        val root = rootInActiveWindow ?: return false
        val scrollableNode = searchNode(root) { it.isScrollable } ?: return false
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        val result = scrollableNode.performAction(action)
        Log.i(TAG, "scroll (forward=$forward) result: $result")
        return result
    }

    fun dispatchTap(x: Float, y: Float): Boolean {
        if (!paymentProtectionAgent.isAutomationPermitted(currentForegroundPackage)) {
            Log.w(TAG, "dispatchTap blocked by PaymentProtectionAgent for package '$currentForegroundPackage'")
            return false
        }
        val path = Path().apply {
            moveTo(x, y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 50)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun performSwipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 300L): Boolean {
        if (!paymentProtectionAgent.isAutomationPermitted(currentForegroundPackage)) {
            Log.w(TAG, "performSwipe blocked by PaymentProtectionAgent for package '$currentForegroundPackage'")
            return false
        }
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    /**
     * Finds and toggles a settings switch (e.g. Wi-Fi or Bluetooth),
     * verifies state, and automatically navigates back so settings doesn't remain stuck on screen.
     */
    fun toggleSettingSwitch(turnOn: Boolean, keywords: List<String>): Boolean {
        // Poll for window and nodes to appear (up to 2000ms)
        for (attempt in 0 until 14) {
            try { Thread.sleep(120) } catch (e: Exception) {}
            val root = rootInActiveWindow ?: continue

            // 1. First look for checkable switches
            val switches = mutableListOf<AccessibilityNodeInfo>()
            collectCheckableNodes(root, switches)

            if (switches.isNotEmpty()) {
                // Find best matching switch (associated with keywords or single switch)
                var targetSwitch: AccessibilityNodeInfo? = null
                if (switches.size == 1) {
                    targetSwitch = switches.first()
                } else {
                    for (sw in switches) {
                        if (hasNearbyText(sw, keywords)) {
                            targetSwitch = sw
                            break
                        }
                    }
                    if (targetSwitch == null) {
                        targetSwitch = switches.first()
                    }
                }

                if (targetSwitch.isChecked != turnOn) {
                    val clicked = clickNode(targetSwitch) || targetSwitch.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    if (clicked) {
                        try { Thread.sleep(300) } catch (e: Exception) {}
                        navigateBack()
                        return true
                    }
                } else {
                    // Already in target state!
                    navigateBack()
                    return true
                }
            }

            // 2. Look for clickable items matching keywords directly (e.g. "Use Wi-Fi", "Wi-Fi", "Turn on")
            for (kw in keywords) {
                val node = findNodeByText(kw, true)
                if (node != null) {
                    var clickable: AccessibilityNodeInfo? = node
                    while (clickable != null && !clickable.isClickable) {
                        clickable = clickable.parent
                    }
                    if (clickable != null) {
                        val clicked = clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        if (clicked) {
                            try { Thread.sleep(300) } catch (e: Exception) {}
                            navigateBack()
                            return true
                        }
                    }
                }
            }
        }
        return false
    }

    /**
     * Confirms system prompt dialogs (e.g. "Allow" for Bluetooth enable prompt).
     */
    fun confirmSystemDialog(keywords: List<String> = listOf("Allow", "Turn on", "Enable", "OK")): Boolean {
        for (attempt in 0 until 10) {
            try { Thread.sleep(120) } catch (e: Exception) {}
            for (kw in keywords) {
                val node = findNodeByText(kw, false) ?: findNodeByText(kw, true)
                if (node != null && clickNode(node)) {
                    return true
                }
            }
        }
        return false
    }

    private fun collectCheckableNodes(node: AccessibilityNodeInfo?, list: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val cls = node.className?.toString() ?: ""
        val id = node.viewIdResourceName ?: ""
        if (node.isCheckable ||
            cls.contains("Switch", true) ||
            cls.contains("CompoundButton", true) ||
            cls.contains("ToggleButton", true) ||
            id.contains("switch", true)
        ) {
            list.add(node)
        }
        for (i in 0 until node.childCount) {
            collectCheckableNodes(node.getChild(i), list)
        }
    }

    private fun hasNearbyText(node: AccessibilityNodeInfo?, keywords: List<String>): Boolean {
        if (node == null) return false
        var current: AccessibilityNodeInfo? = node
        for (lvl in 0 until 3) {
            current = current?.parent ?: break
            for (i in 0 until current.childCount) {
                val child = current.getChild(i) ?: continue
                val text = child.text?.toString() ?: child.contentDescription?.toString() ?: ""
                for (kw in keywords) {
                    if (text.contains(kw, true)) return true
                }
            }
        }
        return false
    }
}
