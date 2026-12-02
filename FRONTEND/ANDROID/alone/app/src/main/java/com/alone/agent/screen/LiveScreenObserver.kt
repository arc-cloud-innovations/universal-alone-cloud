package com.alone.agent.screen

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.accessibility.AloneAccessibilityService

/**
 * Observes the active Android screen via AccessibilityService.
 * Converts raw UI hierarchy into a structured, semantic LiveScreenState.
 */
class LiveScreenObserver(private val context: Context) {

    companion object {
        private const val TAG = "LiveScreenObserver"
        private const val MAX_ELEMENTS_TO_COLLECT = 80
    }

    @Volatile
    private var cachedScreenState: LiveScreenState? = null
    @Volatile
    private var lastObservedTimestamp: Long = 0L

    /**
     * Captures and returns the live screen state.
     * If cached within 400ms and no new event occurred, returns cached state for performance.
     */
    fun captureLiveScreen(forceRefresh: Boolean = false): LiveScreenState {
        val now = System.currentTimeMillis()
        val cached = cachedScreenState
        if (!forceRefresh && cached != null && (now - lastObservedTimestamp < 400L)) {
            return cached
        }

        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            Log.w(TAG, "AloneAccessibilityService not running. Screen hierarchy unavailable.")
            return LiveScreenState(
                appName = "System",
                screenTitle = "Unknown Screen"
            )
        }

        val rootNode = a11y.getActiveWindowRoot() ?: a11y.rootInActiveWindow
        if (rootNode == null) {
            Log.w(TAG, "rootInActiveWindow is null. Cannot inspect screen.")
            return LiveScreenState(
                packageName = a11y.currentForegroundPackage,
                appName = resolveAppName(a11y.currentForegroundPackage)
            )
        }

        val pkgName = rootNode.packageName?.toString() ?: a11y.currentForegroundPackage
        val appName = resolveAppName(pkgName)

        val elements = mutableListOf<UiElement>()
        traverseNodeTree(rootNode, elements)

        val title = detectScreenTitle(elements)

        val newState = LiveScreenState(
            packageName = pkgName,
            appName = appName,
            screenTitle = title,
            elements = elements,
            timestamp = now
        )

        cachedScreenState = newState
        lastObservedTimestamp = now
        Log.i(TAG, "Captured screen for '$appName' ($pkgName) with ${elements.size} elements. Title: '$title'")
        return newState
    }

    /**
     * Converts live accessibility observations into a normalized, structured ScreenState.
     */
    fun observeScreenState(forceRefresh: Boolean = true): ScreenState {
        val liveState = captureLiveScreen(forceRefresh = forceRefresh)
        val a11y = AloneAccessibilityService.instance
        val focusedNode = a11y?.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

        val focusedUiElement = focusedNode?.let { node ->
            UiElement(
                id = node.viewIdResourceName ?: "",
                text = node.text?.toString() ?: "",
                contentDescription = node.contentDescription?.toString() ?: "",
                role = UiElementRole.EDIT_TEXT,
                className = node.className?.toString() ?: "",
                clickable = node.isClickable,
                editable = node.isEditable,
                isEnabled = node.isEnabled,
                node = node
            )
        }

        val searchControls = liveState.clickableElements.filter {
            SearchCandidateScorer.scoreSearchControl(it) > 30
        }.sortedByDescending { SearchCandidateScorer.scoreSearchControl(it) }

        val editableFields = liveState.elements.filter {
            it.isEditable || SearchCandidateScorer.scoreSearchInput(it) > 30
        }.sortedByDescending { SearchCandidateScorer.scoreSearchInput(it) }

        val buttons = liveState.elements.filter {
            it.role == UiElementRole.BUTTON || it.role == UiElementRole.IMAGE_BUTTON || (it.clickable && it.text.isNotBlank())
        }

        val isResults = liveState.screenRole == ScreenRole.SEARCH_RESULTS ||
                liveState.mediaCards.isNotEmpty() ||
                liveState.visibleTexts.any { it.contains("results", ignoreCase = true) || it.contains("filters", ignoreCase = true) }

        return ScreenState(
            packageName = liveState.packageName,
            applicationName = liveState.appName,
            screenDescription = liveState.screenTitle,
            searchControls = searchControls,
            editableFields = editableFields,
            buttons = buttons,
            clickableElements = liveState.clickableElements,
            focusedElement = focusedUiElement,
            visibleText = liveState.visibleTexts,
            isResultsScreen = isResults,
            timestamp = liveState.timestamp
        )
    }

    private fun traverseNodeTree(node: AccessibilityNodeInfo?, list: MutableList<UiElement>) {
        if (node == null || list.size >= MAX_ELEMENTS_TO_COLLECT) return

        val rect = Rect()
        node.getBoundsInScreen(rect)

        val text = node.text?.toString()?.trim() ?: ""
        val desc = node.contentDescription?.toString()?.trim() ?: ""
        val id = node.viewIdResourceName ?: ""
        val className = node.className?.toString() ?: ""

        val isClickable = node.isClickable
        val isEditable = node.isEditable
        val isScrollable = node.isScrollable
        val isCheckable = node.isCheckable
        val isChecked = node.isChecked
        val isSelected = node.isSelected
        val isEnabled = node.isEnabled

        val hasContent = text.isNotBlank() || desc.isNotBlank()
        val isActionable = isClickable || isEditable || isScrollable || isCheckable

        // Filter out empty, non-interactive layout containers
        if (hasContent || isActionable) {
            val role = deduceRole(className, isClickable, isEditable, isScrollable, isCheckable, hasContent)
            list.add(
                UiElement(
                    id = id,
                    text = text,
                    contentDescription = desc,
                    role = role,
                    className = className,
                    clickable = isClickable,
                    longClickable = node.isLongClickable,
                    editable = isEditable,
                    scrollable = isScrollable,
                    checkable = isCheckable,
                    isChecked = isChecked,
                    isSelected = isSelected,
                    isEnabled = isEnabled,
                    isVisible = node.isVisibleToUser,
                    bounds = rect,
                    node = node
                )
            )
        }

        for (i in 0 until node.childCount) {
            if (list.size >= MAX_ELEMENTS_TO_COLLECT) break
            traverseNodeTree(node.getChild(i), list)
        }
    }

    private fun deduceRole(
        className: String,
        isClickable: Boolean,
        isEditable: Boolean,
        isScrollable: Boolean,
        isCheckable: Boolean,
        hasContent: Boolean
    ): UiElementRole {
        return when {
            className.contains("Switch", ignoreCase = true) || className.contains("ToggleButton", ignoreCase = true) -> UiElementRole.SWITCH
            className.contains("CheckBox", ignoreCase = true) || (isCheckable && !className.contains("Switch")) -> UiElementRole.CHECKBOX
            className.contains("EditText", ignoreCase = true) || isEditable -> UiElementRole.EDIT_TEXT
            className.contains("FloatingActionButton", ignoreCase = true) -> UiElementRole.BUTTON
            className.contains("ImageButton", ignoreCase = true) -> UiElementRole.IMAGE_BUTTON
            className.contains("Button", ignoreCase = true) -> UiElementRole.BUTTON
            className.contains("Tab", ignoreCase = true) -> UiElementRole.TAB
            className.contains("MenuItem", ignoreCase = true) -> UiElementRole.MENU_ITEM
            className.contains("SeekBar", ignoreCase = true) || className.contains("Slider", ignoreCase = true) -> UiElementRole.SLIDER
            isClickable && className.contains("ImageView", ignoreCase = true) -> UiElementRole.IMAGE_BUTTON
            isClickable && hasContent -> UiElementRole.BUTTON
            isScrollable -> UiElementRole.CONTAINER
            hasContent -> UiElementRole.TEXT_VIEW
            else -> UiElementRole.UNKNOWN
        }
    }

    private fun detectScreenTitle(elements: List<UiElement>): String {
        // Look for prominent heading text in the top portion of the screen
        val topHeadings = elements.filter { elem ->
            elem.bounds.top < 350 && elem.text.isNotBlank() && elem.text.length in 3..40
        }

        // Toolbar title or first text
        val titleCandidate = topHeadings.firstOrNull { elem ->
            elem.id.contains("title", ignoreCase = true) || elem.id.contains("toolbar", ignoreCase = true) || elem.id.contains("header", ignoreCase = true)
        } ?: topHeadings.firstOrNull()

        return titleCandidate?.text ?: ""
    }

    fun resolveAppName(packageName: String): String {
        if (packageName.isBlank()) return "Current App"

        // Common known packages
        when (packageName) {
            "com.google.android.youtube", "com.google.android.apps.youtube.mango" -> return "YouTube"
            "com.android.chrome" -> return "Chrome"
            "com.android.settings", "com.google.android.settings" -> return "Settings"
            "com.google.android.keep", "com.samsung.android.app.notes", "com.miui.notes" -> return "Notes"
            "com.google.android.apps.photos", "com.sec.android.gallery3d" -> return "Gallery"
            "com.google.android.apps.maps" -> return "Google Maps"
            "com.whatsapp" -> return "WhatsApp"
            "com.spotify.music" -> return "Spotify"
            "com.android.camera", "com.google.android.GoogleCamera", "com.sec.android.app.camera" -> return "Camera"
            "com.google.android.calculator", "com.sec.android.app.popupcalculator" -> return "Calculator"
            "com.google.android.apps.messaging" -> return "Messages"
            "com.google.android.gm" -> return "Gmail"
        }

        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            packageName.substringAfterLast(".").replaceFirstChar { it.uppercase() }
        }
    }
}
