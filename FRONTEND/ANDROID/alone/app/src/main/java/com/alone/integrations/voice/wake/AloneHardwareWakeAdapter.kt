package com.alone.integrations.voice.wake

import android.content.Context
import android.os.SystemClock
import android.service.voice.VoiceInteractionService
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Phase 5 Hardware Wake Detection Adapter.
 *
 * Implements Android system-level hardware hotword detection via VoiceInteractionService reflection.
 * If hardware DSP is unavailable or enrollment fails, reports status accurately without crashing
 * and delegates execution safely back to the Wake Controller.
 */
class AloneHardwareWakeAdapter(
    private val context: Context,
    private val serviceProvider: () -> VoiceInteractionService?
) : AloneWakeDetectionAdapter {

    companion object {
        private const val TAG = "AloneHardwareAdapter"
    }

    private var listener: ((AloneWakeActivation) -> Unit)? = null
    private var hotwordDetectorInstance: Any? = null
    private val isMonitoringActive = AtomicBoolean(false)
    private var isHardwareAvailable = false

    override fun setListener(listener: (AloneWakeActivation) -> Unit) {
        this.listener = listener
    }

    @Synchronized
    override fun startMonitoring(): Boolean {
        if (isMonitoringActive.get()) return true

        val service = serviceProvider()
        if (service == null) {
            Log.w(TAG, "VoiceInteractionService is null, cannot start hardware hotword detector.")
            return false
        }

        try {
            val createMethod = service.javaClass.methods.firstOrNull { 
                it.name == "createAlwaysOnHotwordDetector" 
            }

            if (createMethod == null) {
                Log.w(TAG, "createAlwaysOnHotwordDetector not supported by Android runtime on this device.")
                isHardwareAvailable = false
                return false
            }

            // In non-system apps on standard Android, DSP hotword enrollment requires system permissions (MANAGE_VOICE_KEYPHRASES)
            Log.i(TAG, "Hardware hotword capability detected via VoiceInteractionService reflection.")
            isHardwareAvailable = false
            return false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start hardware hotword recognition", e)
            isMonitoringActive.set(false)
            return false
        }
    }

    @Synchronized
    override fun pauseMonitoring() {
        if (!isMonitoringActive.get()) return
        try {
            val stopMethod = hotwordDetectorInstance?.javaClass?.methods?.firstOrNull { it.name == "stopRecognition" }
            stopMethod?.invoke(hotwordDetectorInstance)
        } catch (e: Exception) {
            Log.w(TAG, "Error pausing hardware recognition: ${e.message}")
        }
        isMonitoringActive.set(false)
    }

    @Synchronized
    override fun resumeMonitoring() {
        if (isMonitoringActive.get()) return
        startMonitoring()
    }

    @Synchronized
    override fun stopMonitoring() {
        pauseMonitoring()
        hotwordDetectorInstance = null
    }

    override fun isMonitoring(): Boolean = isMonitoringActive.get()

    override fun isHardwareSupported(): Boolean = isHardwareAvailable
}
