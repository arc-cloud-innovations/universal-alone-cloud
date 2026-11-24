package com.alone.integrations.voice.wake

import android.content.Context
import android.os.PowerManager
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates dual detection paths (Phase 4 Screen-On Neural Software vs. Phase 5 Hardware DSP).
 *
 * Requirements enforced:
 * - One authoritative state owner (AloneWakeController).
 * - Prioritizes Hardware DSP when available and enrolled.
 * - Dynamically falls back to Phase 4 Software detection on hardware failure or lack of support.
 * - Suppresses simultaneous microphone recording (avoids dual active audio streams).
 * - Never claims screen-off wake capability on unsupported hardware.
 */
class AloneWakeModeCoordinator(
    private val context: Context?,
    val softwareAdapter: AloneWakeDetectionAdapter,
    val hardwareAdapter: AloneWakeDetectionAdapter,
    private val capabilityManager: AloneHardwareCapabilityManager? = null
) : AloneWakeDetectionAdapter {

    companion object {
        private const val TAG = "AloneWakeCoordinator"
    }

    private var masterListener: ((AloneWakeActivation) -> Unit)? = null
    private val isMonitoringActive = AtomicBoolean(false)
    private val powerManager = context?.getSystemService(Context.POWER_SERVICE) as? PowerManager

    var activePath: DetectionPath = DetectionPath.NONE
        private set

    enum class DetectionPath {
        NONE,
        SOFTWARE_NEURAL,
        HARDWARE_DSP
    }

    init {
        // Wire listeners from both adapters to the unified coordinator listener
        softwareAdapter.setListener { activation ->
            handleUnifiedActivation(activation)
        }
        hardwareAdapter.setListener { activation ->
            handleUnifiedActivation(activation)
        }
    }

    override fun setListener(listener: (AloneWakeActivation) -> Unit) {
        this.masterListener = listener
    }

    @Synchronized
    override fun startMonitoring(): Boolean {
        if (isMonitoringActive.get()) return true

        val isScreenOn = powerManager?.isInteractive ?: true
        val canUseHardware = hardwareAdapter.isHardwareSupported()

        if (canUseHardware) {
            val hwStarted = hardwareAdapter.startMonitoring()
            if (hwStarted) {
                activePath = DetectionPath.HARDWARE_DSP
                isMonitoringActive.set(true)
                Log.i(TAG, "Active wake path set to HARDWARE_DSP")
                return true
            }
        }

        // Fallback: Phase 4 Screen-On Software Detection
        if (isScreenOn) {
            val swStarted = softwareAdapter.startMonitoring()
            if (swStarted) {
                activePath = DetectionPath.SOFTWARE_NEURAL
                isMonitoringActive.set(true)
                Log.i(TAG, "Active wake path set to SOFTWARE_NEURAL (Screen-On Fallback)")
                return true
            }
        } else {
            Log.w(TAG, "Screen is off and hardware DSP is unavailable. Cannot start software microphone capture.")
        }

        activePath = DetectionPath.NONE
        isMonitoringActive.set(false)
        return false
    }

    @Synchronized
    override fun pauseMonitoring() {
        softwareAdapter.pauseMonitoring()
        hardwareAdapter.pauseMonitoring()
        isMonitoringActive.set(false)
        activePath = DetectionPath.NONE
    }

    @Synchronized
    override fun resumeMonitoring() {
        startMonitoring()
    }

    @Synchronized
    override fun stopMonitoring() {
        softwareAdapter.stopMonitoring()
        hardwareAdapter.stopMonitoring()
        isMonitoringActive.set(false)
        activePath = DetectionPath.NONE
    }

    override fun isMonitoring(): Boolean = isMonitoringActive.get()

    override fun isHardwareSupported(): Boolean = hardwareAdapter.isHardwareSupported()

    private fun handleUnifiedActivation(activation: AloneWakeActivation) {
        Log.i(TAG, "Unified wake activation from source=${activation.source} keyword=${activation.keyword}")
        // Immediately pause both adapters before handing over audio to the main assistant session
        pauseMonitoring()
        masterListener?.invoke(activation)
    }
}
