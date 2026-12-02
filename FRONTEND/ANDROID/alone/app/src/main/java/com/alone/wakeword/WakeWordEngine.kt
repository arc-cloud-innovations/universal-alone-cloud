package com.alone.wakeword

/**
 * Pluggable Wake-Word Engine abstraction.
 * Allows replacing wake-word detection libraries (e.g. Local acoustic, Picovoice, Vosk, Whisper)
 * without modifying the rest of ALONE.
 */
interface WakeWordEngine {
    fun initialize(): Boolean = true
    fun start(): Boolean
    fun stop()
    fun pause()
    fun resume()
    fun setListener(listener: WakeWordListener)
    fun isMonitoring(): Boolean
    fun isRunning(): Boolean = isMonitoring()
    fun release() { stop() }
}

interface WakeWordListener {
    fun onWakeWordDetected(keyword: String = "Hey ALONE")
    fun onWakeWordError(error: Throwable)
}

/**
 * Fake WakeWordEngine for deterministic unit testing and development simulation.
 */
class FakeWakeWordEngine : WakeWordEngine {
    private var listener: WakeWordListener? = null
    private var running = false
    var isPaused = false
        private set

    override fun isRunning(): Boolean = running

    override fun start(): Boolean {
        running = true
        isPaused = false
        return true
    }

    override fun stop() {
        running = false
        isPaused = false
    }

    override fun pause() {
        isPaused = true
    }

    override fun resume() {
        isPaused = false
        running = true
    }

    override fun setListener(listener: WakeWordListener) {
        this.listener = listener
    }

    override fun isMonitoring(): Boolean = running && !isPaused

    fun simulateWakeWord(keyword: String = "Hey ALONE") {
        listener?.onWakeWordDetected(keyword)
    }

    fun simulateError(error: Throwable) {
        listener?.onWakeWordError(error)
    }
}
