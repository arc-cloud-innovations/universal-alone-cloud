package com.alone.wakeword

import android.content.Context
import android.util.Log

/**
 * High-level manager coordinating the local wake-word subsystem for "Hey ALONE".
 *
 * Implements WakeWordListener and bridges between the raw acoustic/neural engine
 * and the system VoiceInteractionService/AssistantController.
 *
 * Supports engine replacement (e.g. FakeWakeWordEngine for tests) and
 * simulateWakeWord() for development simulation without requiring physical audio.
 */
class AloneWakeWordManager(
    private val context: Context? = null,
    var engine: WakeWordEngine = context?.let { LightweightUnifiedWakeEngine(it) } ?: FakeWakeWordEngine()
) : WakeWordListener {

    constructor(engine: WakeWordEngine) : this(context = null, engine = engine)

    companion object {
        private const val TAG = "AloneWakeWordManager"
    }

    private val listeners = mutableListOf<(String) -> Unit>()
    private val errorListeners = mutableListOf<(Throwable) -> Unit>()

    init {
        engine.setListener(this)
    }

    fun addWakeWordListener(listener: (String) -> Unit) {
        listeners.add(listener)
    }

    fun removeWakeWordListener(listener: (String) -> Unit) {
        listeners.remove(listener)
    }

    fun addErrorListener(listener: (Throwable) -> Unit) {
        errorListeners.add(listener)
    }

    fun start(): Boolean {
        Log.i(TAG, "Starting wake-word engine monitoring...")
        return engine.start()
    }

    fun stop() {
        Log.i(TAG, "Stopping wake-word engine...")
        engine.stop()
    }

    fun pause() {
        Log.i(TAG, "Pausing wake-word engine to release microphone for command capture...")
        engine.pause()
    }

    fun resume() {
        Log.i(TAG, "Resuming silent wake-word engine...")
        engine.resume()
    }

    val isMonitoring: Boolean
        get() = engine.isMonitoring()

    /**
     * Development and testing entry point to simulate "Hey ALONE" detection
     * using the exact same production pipeline without microphone audio.
     */
    fun simulateWakeWord(keyword: String = "Hey ALONE") {
        Log.i(TAG, "simulateWakeWord triggered for: \"$keyword\"")
        onWakeWordDetected(keyword)
    }

    override fun onWakeWordDetected(keyword: String) {
        Log.i(TAG, "Wake word triggered: \"$keyword\"")
        // Pause local engine immediately so command SpeechToText has free mic access
        engine.pause()
        for (listener in listeners) {
            try {
                listener(keyword)
            } catch (e: Exception) {
                Log.w(TAG, "Error notifying wake-word listener: ${e.message}")
            }
        }
    }

    override fun onWakeWordError(error: Throwable) {
        Log.w(TAG, "Wake word engine error: ${error.message}", error)
        for (listener in errorListeners) {
            try {
                listener(error)
            } catch (e: Exception) {
                Log.w(TAG, "Error notifying wake error listener: ${e.message}")
            }
        }
    }
}
