package com.alone.agent

import android.content.Context
import com.alone.screen.CurrentAppDetector
import com.alone.screen.ScreenAnalysis
import com.alone.screen.ScreenAnalyzer
import com.alone.screen.ScreenCaptureManager
import com.alone.voice.VoiceLogger

data class DeviceObservation(
    val currentPackage: String?,
    val currentAppName: String?,
    val screenAnalysis: ScreenAnalysis,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Observes the current device and application environment during agent execution loops.
 */
class ObservationEngine(context: Context) {

    private val appDetector = CurrentAppDetector(context)
    private val captureManager = ScreenCaptureManager(context)
    private val screenAnalyzer = ScreenAnalyzer()

    fun observe(): DeviceObservation {
        val pkg = appDetector.getCurrentForegroundPackage()
        val appName = appDetector.getCurrentAppName()
        val capture = captureManager.captureCurrentScreen()
        val analysis = screenAnalyzer.analyze(capture)

        VoiceLogger.observe("Observation: pkg=$pkg, app=$appName, screenType=${analysis.type}")
        return DeviceObservation(
            currentPackage = pkg,
            currentAppName = appName,
            screenAnalysis = analysis
        )
    }
}
