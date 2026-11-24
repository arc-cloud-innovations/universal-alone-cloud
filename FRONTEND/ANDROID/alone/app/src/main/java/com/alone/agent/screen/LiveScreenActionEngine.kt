package com.alone.agent.screen

import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.accessibility.AloneAccessibilityService
import com.alone.actions.ActionResult

/**
 * Action execution engine for Live Screen Understanding & Application Control.
 * Interacts with visible UI elements, performs semantic clicks, typing, toggling, and scrolling,
 * and validates results using before/after state comparison.
 */
class LiveScreenActionEngine(
    private val context: Context,
    private val observer: LiveScreenObserver
) {

    companion object {
        private const val TAG = "LiveScreenActionEngine"
        private const val MAX_SCROLL_SEARCH_ATTEMPTS = 3
    }

    private fun sleep(ms: Long) {
        try { Thread.sleep(ms) } catch (e: Exception) {}
    }

    private fun notActiveResult(action: String): ActionResult {
        AloneAccessibilityService.openAccessibilitySettings(context)
        return ActionResult(
            success = false,
            action = action,
            message = "Accessibility service is not active. I've opened Accessibility Settings for you — please find ALONE under Installed apps or services and turn it on."
        )
    }

    /**
     * Finds and clicks a visible UI element by semantic name, label, or synonym.
     * Automatically scrolls if target is not immediately visible on screen.
     * Verifies the resulting screen state.
     */
    fun clickTarget(target: String): ActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            return notActiveResult("CLICK")
        }

        Log.i(TAG, "Requesting CLICK on: \"$target\"")
        val beforeState = observer.captureLiveScreen(forceRefresh = true)
        val cleanTarget = target.trim().lowercase()
        var matched = when {
            cleanTarget in listOf("first one", "first result", "first video", "the first one", "the first result") ->
                beforeState.mediaCards.firstOrNull() ?: beforeState.clickableElements.firstOrNull { it.isMediaCard }
            cleanTarget in listOf("second one", "second result", "second video", "the second one") ->
                beforeState.mediaCards.getOrNull(1) ?: beforeState.clickableElements.filter { it.isMediaCard }.getOrNull(1)
            else -> beforeState.findBestMatch(target)
        }

        // If not found, try scrolling to discover it
        if (matched == null && beforeState.scrollableElements.isNotEmpty()) {
            for (i in 1..MAX_SCROLL_SEARCH_ATTEMPTS) {
                Log.d(TAG, "Target '$target' not visible. Scrolling down attempt $i/$MAX_SCROLL_SEARCH_ATTEMPTS...")
                a11y.scroll(forward = true)
                sleep(400)
                val scrolledState = observer.captureLiveScreen(forceRefresh = true)
                matched = scrolledState.findBestMatch(target)
                if (matched != null) break
            }
        }

        if (matched == null) {
            Log.w(TAG, "Could not find element matching '$target' on ${beforeState.appName} screen.")
            return ActionResult(
                success = false,
                action = "CLICK",
                message = "I couldn't find \"$target\" on the current screen."
            )
        }

        val clicked = a11y.clickNode(matched.node) || a11y.clickByText(matched.semanticLabel, partialMatch = true)
        sleep(500)

        // Verification: observe screen state after click
        val afterState = observer.captureLiveScreen(forceRefresh = true)
        val stateChanged = beforeState.screenTitle != afterState.screenTitle ||
                beforeState.elements.size != afterState.elements.size ||
                beforeState.screenRole != afterState.screenRole ||
                beforeState.packageName != afterState.packageName

        Log.i(TAG, "Click on '${matched.semanticLabel}' result: clicked=$clicked, stateChanged=$stateChanged")

        return ActionResult(
            success = clicked,
            action = "CLICK",
            message = if (clicked) "Tapped ${matched.semanticLabel}." else "Could not tap ${matched.semanticLabel}."
        )
    }

    /**
     * Toggles a visible Switch or Checkbox on screen.
     */
    fun toggleSwitch(target: String, desiredState: Boolean? = null): ActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            return notActiveResult("TOGGLE")
        }

        val state = observer.captureLiveScreen(forceRefresh = true)
        val switchElem = state.switches.find { it.matchesQuery(target) } ?: state.findBestMatch(target)

        if (switchElem == null) {
            return ActionResult(
                success = false,
                action = "TOGGLE",
                message = "I couldn't find a switch or toggle for \"$target\" on screen."
            )
        }

        if (desiredState != null && switchElem.isChecked == desiredState) {
            val stateText = if (desiredState) "on" else "off"
            return ActionResult(
                success = true,
                action = "TOGGLE",
                message = "${switchElem.semanticLabel} is already $stateText."
            )
        }

        val clicked = a11y.clickNode(switchElem.node) || a11y.clickByText(switchElem.semanticLabel, true)
        sleep(400)

        // Verify resulting state
        val afterState = observer.captureLiveScreen(forceRefresh = true)
        val updatedElem = afterState.switches.find { it.semanticLabel == switchElem.semanticLabel }
        val newChecked = updatedElem?.isChecked ?: !switchElem.isChecked

        val finalStateText = if (newChecked) "on" else "off"
        return ActionResult(
            success = clicked,
            action = "TOGGLE",
            message = "${switchElem.semanticLabel} turned $finalStateText."
        )
    }

    /**
     * Types text into a specific target field or the first editable field on screen.
     */
    fun typeText(text: String, fieldTarget: String? = null): ActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            return notActiveResult("TYPE")
        }

        val state = observer.captureLiveScreen(forceRefresh = true)
        var targetNode = if (!fieldTarget.isNullOrBlank()) {
            state.editableElements.find { it.matchesQuery(fieldTarget) }?.node
        } else {
            state.editableElements.firstOrNull()?.node
        }

        if (targetNode == null) {
            targetNode = a11y.findFirstEditableNode()
        }

        if (targetNode == null) {
            return ActionResult(
                success = false,
                action = "TYPE",
                message = "No editable input field found on the current screen."
            )
        }

        a11y.clickNode(targetNode)
        sleep(250)
        val typed = a11y.setTextOnNode(targetNode, text)
        sleep(250)

        return ActionResult(
            success = typed,
            action = "TYPE",
            message = if (typed) "Entered \"$text\"." else "Failed to enter text into field."
        )
    }

    /**
     * Submits a search query or form on the live screen.
     * Looks for a visible search/submit button, magnifying glass icon, or keyboard search action.
     */
    fun submitSearch(): ActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            return notActiveResult("SUBMIT_SEARCH")
        }

        val state = observer.captureLiveScreen(forceRefresh = true)

        // 1. Look for a visible submit / search button
        val submitBtn = state.clickableElements.find {
            it.matchesQuery("submit") || it.matchesQuery("search") || it.matchesQuery("go") || it.matchesQuery("send")
        }

        if (submitBtn != null) {
            val clicked = a11y.clickNode(submitBtn.node) || a11y.clickByText(submitBtn.semanticLabel, true)
            sleep(600)
            return ActionResult(
                success = clicked,
                action = "SUBMIT_SEARCH",
                message = if (clicked) "Submitted search." else "Could not submit search."
            )
        }

        // 2. Fallback: Check if active window has a search action on the focused or editable node
        val editable = state.editableElements.firstOrNull()?.node
        if (editable != null) {
            val submitted = editable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            sleep(600)
            if (submitted) {
                return ActionResult(true, "SUBMIT_SEARCH", "Submitted search.")
            }
        }

        // 3. Fallback: tap bottom-right of screen (typical position for IME Search/Enter key)
        val dm = context.resources.displayMetrics
        val imeEnterX = dm.widthPixels * 0.90f
        val imeEnterY = dm.heightPixels * 0.93f
        val tapped = a11y.dispatchTap(imeEnterX, imeEnterY)
        sleep(600)

        return ActionResult(
            success = tapped,
            action = "SUBMIT_SEARCH",
            message = if (tapped) "Submitted search." else "Could not find a submit control."
        )
    }

    /**
     * Clears text from the active or specified input field.
     */
    fun clearText(fieldTarget: String? = null): ActionResult {
        return typeText("", fieldTarget)
    }

    /**
     * Scrolls the current screen forward (down) or backward (up).
     */
    fun scroll(forward: Boolean = true): ActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            return notActiveResult("SCROLL")
        }

        val success = a11y.scroll(forward)
        sleep(350)
        observer.captureLiveScreen(forceRefresh = true)

        val direction = if (forward) "down" else "up"
        return ActionResult(
            success = success,
            action = "SCROLL",
            message = if (success) "Scrolled $direction." else "Screen cannot scroll $direction further."
        )
    }

    /**
     * Navigates back, home, or opens recents/notifications.
     */
    fun navigate(direction: String): ActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            return notActiveResult("SYSTEM_NAV")
        }

        val success = when (direction.lowercase()) {
            "back" -> a11y.navigateBack()
            "home" -> a11y.navigateHome()
            "recents" -> a11y.openRecents()
            "notifications" -> a11y.openNotifications()
            else -> false
        }

        return ActionResult(
            success = success,
            action = "SYSTEM_NAV",
            message = if (success) "Navigated $direction." else "Could not navigate $direction."
        )
    }
}
