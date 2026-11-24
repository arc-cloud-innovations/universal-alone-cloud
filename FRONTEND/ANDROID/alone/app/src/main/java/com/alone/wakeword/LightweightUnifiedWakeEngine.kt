package com.alone.wakeword

import android.content.Context
import android.util.Log
import com.alone.integrations.voice.wake.AloneWakeManager
import com.alone.integrations.voice.wake.AloneWakeState

/**
 * Lightweight, unified WakeWordEngine adapter that delegates directly to
 * AloneWakeManager (the single authority over AudioRecord, neural spotter, and DSP).
 *
 * Prevents multiple concurrent AudioRecord instances and ensures zero-lag,
 * low-power wake listening.
 */
class LightweightUnifiedWakeEngine(
    private val context: Context
) : WakeWordEngine {

    companion object {
        private const val TAG = "LightweightWakeEngine"
    }

    private var listener: WakeWordListener? = null
    private val wakeManager by lazy { AloneWakeManager.getInstance(context) }
    private var isEngineRunning = false

    override fun initialize(): Boolean {
        return true
    }

    override fun start(): Boolean {
        Log.i(TAG, "Starting Lightweight Unified Wake Engine via AloneWakeManager...")
        isEngineRunning = true
        return wakeManager.start()
    }

    override fun stop() {
        Log.i(TAG, "Stopping Lightweight Unified Wake Engine...")
        isEngineRunning = false
        wakeManager.stop()
    }

    override fun pause() {
        Log.i(TAG, "Pausing Unified Wake Engine (releasing mic)...")
        wakeManager.modeCoordinator.pauseMonitoring()
    }

    override fun resume() {
        Log.i(TAG, "Resuming Unified Wake Engine...")
        if (isEngineRunning) {
            wakeManager.modeCoordinator.resumeMonitoring()
        }
    }

    override fun setListener(listener: WakeWordListener) {
        this.listener = listener
    }

    override fun isMonitoring(): Boolean {
        val st = wakeManager.state.value
        return st == AloneWakeState.SOFTWARE_STANDBY || st == AloneWakeState.HARDWARE_STANDBY
    }

    override fun isRunning(): Boolean = isEngineRunning
}
