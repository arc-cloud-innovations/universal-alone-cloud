package com.alone.screen

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService
import com.alone.voice.VoiceLogger

data class ScreenCaptureData(
    val packageName: String,
    val visibleTexts: List<String>,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Manages on-demand screen data capture.
 * Respects user privacy: only inspects screen when the active task requires observation.
 */
class ScreenCaptureManager(private val context: Context) {

    fun captureCurrentScreen(): ScreenCaptureData {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            VoiceLogger.observe("Accessibility service inactive; returning empty screen capture.")
            return ScreenCaptureData("System", emptyList())
        }

        val pkg = a11y.currentForegroundPackage.ifBlank { "System" }
        val texts = a11y.dumpScreenHierarchy().mapNotNull { it.text ?: it.contentDescription }

        VoiceLogger.observe("Screen captured for $pkg with ${texts.size} visible elements.")
        return ScreenCaptureData(pkg, texts)
    }
}
