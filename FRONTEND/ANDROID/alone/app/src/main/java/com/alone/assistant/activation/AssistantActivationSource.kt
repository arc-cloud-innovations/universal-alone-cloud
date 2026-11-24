package com.alone.assistant.activation

import android.content.Context
import android.util.Log

/**
 * Modular Assistant Activation Source.
 *
 * Allows ALONE to decouple activation mechanisms cleanly:
 * - AndroidNativeAssistantActivation (Primary: system voice interaction, navigation gestures, assist intents)
 * - CustomHeyAloneDetector (Future / Optional: always-listening wake-word engine)
 */
interface AssistantActivationSource {
    val id: String
    val displayName: String
    val isAvailable: Boolean
    var isEnabled: Boolean

    fun start(onActivated: (source: String, payload: Any?) -> Unit)
    fun stop()
    fun pause()
    fun resume()
}

/**
 * Primary Native Android Assistant Activation Source.
 *
 * Activates ALONE whenever the operating system invokes the assistant:
 * - Home button long press
 * - Diagonal corner swipe navigation gesture
 * - Power button hold (on Android 12+)
 * - Dedicated assistant hardware key or earphone trigger
 * - android.intent.action.ASSIST or android.intent.action.VOICE_COMMAND
 */
class AndroidNativeAssistantActivation(private val context: Context) : AssistantActivationSource {
    companion object {
        private const val TAG = "NativeAssistantAct"
        const val ID = "android_native_assistant"
    }

    override val id: String = ID
    override val displayName: String = "Android System Assistant"
    override val isAvailable: Boolean = true
    override var isEnabled: Boolean = true

    private var activationCallback: ((source: String, payload: Any?) -> Unit)? = null

    override fun start(onActivated: (source: String, payload: Any?) -> Unit) {
        activationCallback = onActivated
        Log.i(TAG, "AndroidNativeAssistantActivation ready. Listening for system assistant triggers.")
    }

    /**
     * Called by AloneVoiceInteractionSession, AloneVoiceInteractionService, or AloneAssistantActivity
     * when the Android OS invokes ALONE.
     */
    fun triggerActivation(triggerType: String = "system_assist_gesture", payload: Any? = null) {
        if (!isEnabled) {
            Log.d(TAG, "Native assistant activation received but source is disabled.")
            return
        }
        Log.i(TAG, "Native Assistant Triggered by OS: $triggerType")
        activationCallback?.invoke(triggerType, payload)
    }

    override fun stop() {
        activationCallback = null
    }

    override fun pause() {
        // Native assistant listener does not consume microphone resources while idle
    }

    override fun resume() {
        // No-op
    }
}

/**
 * Decoupled Custom "Hey ALONE" Wake-Word Detector.
 *
 * Kept as an optional / modular activation source.
 * DISABLED BY DEFAULT so the core assistant experience is 100% reliable,
 * battery-efficient, and does not require a permanent background microphone listener.
 */
class CustomHeyAloneDetector(private val context: Context) : AssistantActivationSource {
    companion object {
        private const val TAG = "CustomHeyAloneDet"
        const val ID = "custom_hey_alone"
    }

    override val id: String = ID
    override val displayName: String = "Hey ALONE Wake-Word Detector"
    override val isAvailable: Boolean = true
    override var isEnabled: Boolean = false // Disabled by default

    private var activationCallback: ((source: String, payload: Any?) -> Unit)? = null
    private var isRunning: Boolean = false

    override fun start(onActivated: (source: String, payload: Any?) -> Unit) {
        activationCallback = onActivated
        if (isEnabled) {
            isRunning = true
            Log.i(TAG, "CustomHeyAloneDetector started in background.")
        } else {
            Log.i(TAG, "CustomHeyAloneDetector is disabled. OS native activation is active.")
        }
    }

    override fun stop() {
        isRunning = false
        activationCallback = null
    }

    override fun pause() {
        isRunning = false
    }

    override fun resume() {
        if (isEnabled) {
            isRunning = true
        }
    }
}

/**
 * Coordinates all available assistant activation sources.
 */
class AssistantActivationManager(private val context: Context) {
    companion object {
        private const val TAG = "AssistantActManager"
    }

    val nativeAssistant = AndroidNativeAssistantActivation(context)
    val customWakeWord = CustomHeyAloneDetector(context)

    private val sources: List<AssistantActivationSource> = listOf(nativeAssistant, customWakeWord)
    private var activationListener: ((source: String, payload: Any?) -> Unit)? = null

    fun initialize(onActivated: (source: String, payload: Any?) -> Unit) {
        activationListener = onActivated

        for (source in sources) {
            source.start { sourceName, payload ->
                Log.i(TAG, "Assistant activation received from source '$sourceName'")
                onActivated(sourceName, payload)
            }
        }
        Log.i(TAG, "AssistantActivationManager initialized with ${sources.size} modular sources.")
    }

    fun shutdown() {
        for (source in sources) {
            source.stop()
        }
        activationListener = null
    }

    fun pauseAll() {
        for (source in sources) {
            source.pause()
        }
    }

    fun resumeAll() {
        for (source in sources) {
            source.resume()
        }
    }
}
