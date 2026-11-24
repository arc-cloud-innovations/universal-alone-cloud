package com.alone.device.accessibility

import com.alone.device.AloneUIElement
import com.alone.device.DeviceObservation

/**
 * Controller orchestrating semantic tree reading, node interaction, and observation (Section 9, 10).
 */
class AccessibilityController {

    val reader: AccessibilityNodeReader = AccessibilityNodeReader()
    val executor: AccessibilityActionExecutor = AccessibilityActionExecutor()
    val monitor: AccessibilityEventMonitor = AccessibilityEventMonitor()

    fun observeHierarchy(): List<AloneUIElement> {
        val root = com.alone.accessibility.AloneAccessibilityService.instance?.rootInActiveWindow
        return reader.readTree(root)
    }

    fun click(target: String): DeviceObservation {
        if (!monitor.isAccessibilityActive()) {
            return DeviceObservation(
                success = false,
                details = "Accessibility service is not enabled. Please enable ALONE in Android Settings."
            )
        }

        val clicked = executor.clickElement(target)
        return DeviceObservation(
            success = clicked,
            currentPackage = monitor.getCurrentPackage(),
            targetFound = clicked,
            details = if (clicked) "Clicked '$target'." else "Failed to find or click '$target'."
        )
    }

    fun type(text: String, targetField: String? = null): DeviceObservation {
        if (!monitor.isAccessibilityActive()) {
            return DeviceObservation(
                success = false,
                details = "Accessibility service is not enabled."
            )
        }

        val typed = executor.typeText(text, targetField)
        return DeviceObservation(
            success = typed,
            currentPackage = monitor.getCurrentPackage(),
            details = if (typed) "Entered text into editable field." else "No active editable field found."
        )
    }

    fun scroll(down: Boolean = true): DeviceObservation {
        val scrolled = executor.scroll(down)
        return DeviceObservation(
            success = scrolled,
            details = if (scrolled) "Scrolled screen." else "Could not scroll current window."
        )
    }

    fun isServiceActive(): Boolean = monitor.isAccessibilityActive()
}
