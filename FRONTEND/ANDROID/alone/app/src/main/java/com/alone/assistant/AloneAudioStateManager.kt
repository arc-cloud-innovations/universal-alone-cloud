package com.alone.assistant

import android.util.Log

enum class AudioMode {
    WAKE_WORD_MODE,
    LISTENING_MODE,
    THINKING_MODE,
    TTS_MODE,
    IDLE_MODE
}

/**
 * Manages microphone ownership and audio states to prevent resource contention,
 * audio feedback loops, and continuous microphone leaks.
 */
class AloneAudioStateManager {

    companion object {
        private const val TAG = "AloneAudioStateManager"
    }

    @Volatile
    var currentMode: AudioMode = AudioMode.IDLE_MODE
        private set

    private val modeListeners = mutableListOf<(AudioMode) -> Unit>()

    fun addListener(listener: (AudioMode) -> Unit) {
        modeListeners.add(listener)
        listener(currentMode)
    }

    fun removeListener(listener: (AudioMode) -> Unit) {
        modeListeners.remove(listener)
    }

    @Synchronized
    fun transitionTo(newMode: AudioMode) {
        if (currentMode == newMode) return
        Log.i(TAG, "Audio state transition: $currentMode -> $newMode")
        currentMode = newMode
        for (listener in modeListeners) {
            try {
                listener(newMode)
            } catch (e: Exception) {
                Log.w(TAG, "Error notifying audio state listener: ${e.message}")
            }
        }
    }

    val isMicrophoneActiveForCommands: Boolean
        get() = currentMode == AudioMode.LISTENING_MODE

    val isWakeWordActive: Boolean
        get() = currentMode == AudioMode.WAKE_WORD_MODE
}
