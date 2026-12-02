package com.alone.vision

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService

data class ScreenCapture(
    val screenshotBase64: String? = null,
    val packageName: String,
    val appName: String?,
    val width: Int,
    val height: Int,
    val timestamp: Long = System.currentTimeMillis()
)

data class AndroidVisionAction(
    val action: String, // click, tap, input_text, scroll, back
    val targetElementId: String? = null,
    val targetText: String? = null,
    val x: Float? = null,
    val y: Float? = null,
    val textToInput: String? = null
)

data class ActionResult(
    val success: Boolean,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Controlled gateway interface bridging Stone to Android UI (Section 41).
 */
interface VisionGateway {
    suspend fun captureScreen(): ScreenCapture
    suspend fun getUiHierarchy(): List<UIElement>
    suspend fun performAction(action: AndroidVisionAction): ActionResult
}

class DefaultVisionGateway(private val context: Context) : VisionGateway {

    private val accessibilityBridge get() = AccessibilityBridge(AloneAccessibilityService.instance)

    override suspend fun captureScreen(): ScreenCapture {
        val a11y = AloneAccessibilityService.instance
        val pkg = a11y?.currentForegroundPackage?.ifBlank { "System" } ?: "System"
        val metrics = context.resources.displayMetrics

        return ScreenCapture(
            screenshotBase64 = null,
            packageName = pkg,
            appName = pkg.substringAfterLast("."),
            width = metrics.widthPixels,
            height = metrics.heightPixels
        )
    }

    override suspend fun getUiHierarchy(): List<UIElement> {
        return accessibilityBridge.readHierarchy()
    }

    override suspend fun performAction(action: AndroidVisionAction): ActionResult {
        return when (action.action.lowercase()) {
            "click" -> {
                val target = action.targetText ?: action.targetElementId ?: ""
                val ok = accessibilityBridge.performClick(target)
                ActionResult(ok, if (ok) "Clicked $target" else "Failed to click $target")
            }
            "tap" -> {
                if (action.x != null && action.y != null) {
                    val ok = accessibilityBridge.performTapAt(action.x, action.y)
                    ActionResult(ok, if (ok) "Tapped at (${action.x}, ${action.y})" else "Failed to tap")
                } else {
                    ActionResult(false, "Missing coordinates for tap")
                }
            }
            "input_text", "set_text" -> {
                val ok = accessibilityBridge.performSetText(action.targetText, action.textToInput ?: "")
                ActionResult(ok, if (ok) "Entered text" else "Failed to enter text")
            }
            "scroll" -> {
                val ok = accessibilityBridge.performScroll(true)
                ActionResult(ok, if (ok) "Scrolled forward" else "Failed to scroll")
            }
            "back" -> {
                val ok = accessibilityBridge.performBack()
                ActionResult(ok, if (ok) "Navigated back" else "Failed to navigate back")
            }
            else -> ActionResult(false, "Unsupported action ${action.action}")
        }
    }
}
