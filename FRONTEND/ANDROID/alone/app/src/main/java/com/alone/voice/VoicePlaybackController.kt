package com.alone.voice

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

enum class SpeechPriority {
    BACKGROUND_STATUS,
    NOTIFICATION,
    USER_INTERACTION;

    val weight: Int
        get() = when (this) {
            BACKGROUND_STATUS -> 1
            NOTIFICATION -> 2
            USER_INTERACTION -> 3
        }
}

data class SpeechRequest(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val priority: SpeechPriority = SpeechPriority.USER_INTERACTION,
    val targetLanguage: VoiceLanguage? = null,
    val onAudioEnergy: ((Float) -> Unit)? = null,
    val onComplete: (() -> Unit)? = null
)

/**
 * Controls speech playback, sequential segment execution for mixed English + Telugu,
 * priority queue management, and instant interruption.
 */
class VoicePlaybackController(
    private val providerResolver: () -> VoiceProvider,
    private val profileResolver: () -> AloneVoiceProfile
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val playbackScope = CoroutineScope(Dispatchers.Main)
    private var activeJob: Job? = null

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    @Volatile
    private var currentRequest: SpeechRequest? = null

    fun currentState(): VoiceState = _voiceState.value

    fun isSpeaking(): Boolean = _voiceState.value == VoiceState.SPEAKING || providerResolver().isSpeaking()

    /**
     * Enqueues or immediately plays a speech request based on priority.
     * High priority requests interrupt lower priority requests cleanly.
     */
    fun speak(request: SpeechRequest) {
        val current = currentRequest
        if (current != null && isSpeaking()) {
            if (request.priority.weight >= current.priority.weight) {
                VoiceLogger.voice("Interrupting active speech (${current.priority}) for higher/equal priority request (${request.priority})")
                stop()
            } else {
                VoiceLogger.voice("Dropping lower priority speech (${request.priority}) while active speech (${current.priority}) is running.")
                request.onComplete?.invoke()
                return
            }
        }

        activeJob?.cancel()
        activeJob = playbackScope.launch {
            currentRequest = request
            try {
                executeSpeech(request)
            } catch (e: CancellationException) {
                VoiceLogger.voice("Speech job cancelled/interrupted.")
                _voiceState.value = VoiceState.IDLE
            } catch (e: Exception) {
                VoiceLogger.error("VOICE", "Speech playback error: ${e.message}")
                _voiceState.value = VoiceState.ERROR
            } finally {
                if (currentRequest?.id == request.id) {
                    currentRequest = null
                    _voiceState.value = VoiceState.IDLE
                }
            }
        }
    }

    private suspend fun executeSpeech(request: SpeechRequest) {
        val provider = providerResolver()
        val profile = profileResolver()

        // 1. Normalize speech text
        val normalizedText = SpeechTextNormalizer.normalize(request.text)
        if (normalizedText.isBlank()) {
            request.onComplete?.invoke()
            return
        }

        // 2. Determine target language or segment mixed language
        val detected = VoiceLanguageDetector.detectLanguage(normalizedText)
        val targetLang = if (detected != VoiceLanguage.ENGLISH && request.targetLanguage == VoiceLanguage.ENGLISH) {
            detected
        } else {
            request.targetLanguage ?: detected
        }

        _voiceState.value = VoiceState.PREPARING

        if (targetLang == VoiceLanguage.MIXED) {
            // Mixed English + Telugu segmentation & sequential synthesis
            val segments = VoiceLanguageDetector.segment(normalizedText)
            VoiceLogger.voice("Mixed speech detected: Split into ${segments.size} segments.")

            _voiceState.value = VoiceState.SPEAKING

            for ((index, segment) in segments.withIndex()) {
                val segText = segment.text.trim()
                if (segText.isBlank()) continue

                // Check if interrupted between segments
                if (activeJob?.isCancelled == true) break

                VoiceLogger.voice("Playing segment ${index + 1}/${segments.size} [${segment.language}]: \"$segText\"")

                val result = suspendCoroutine<VoiceResult> { cont ->
                    playbackScope.launch {
                        try {
                            provider.speak(
                                text = segText,
                                language = segment.language,
                                profile = profile,
                                onAudioEnergy = request.onAudioEnergy,
                                onComplete = {
                                    cont.resume(VoiceResult.Success())
                                }
                            )
                        } catch (e: Exception) {
                            VoiceLogger.error("VOICE", "Segment exception: ${e.message}")
                            cont.resume(VoiceResult.Error(VoiceErrorCode.VOICE_PLAYBACK_FAILED, e.message ?: "Error"))
                        }
                    }
                }

                if (result is VoiceResult.Error) {
                    VoiceLogger.error("VOICE", "Segment playback failed: ${result.message}")
                    // If Telugu is unavailable on device, continue remaining English segments cleanly
                }

                // Natural, micro-pause transition between bilingual segments (50ms)
                if (index < segments.size - 1) {
                    delay(50L)
                }
            }
        } else {
            // Single Language Synthesis (English or Telugu)
            _voiceState.value = VoiceState.SPEAKING
            suspendCoroutine<VoiceResult> { cont ->
                playbackScope.launch {
                    try {
                        provider.speak(
                            text = normalizedText,
                            language = targetLang,
                            profile = profile,
                            onAudioEnergy = request.onAudioEnergy,
                            onComplete = {
                                cont.resume(VoiceResult.Success())
                            }
                        )
                    } catch (e: Exception) {
                        VoiceLogger.error("VOICE", "Single speech exception: ${e.message}")
                        cont.resume(VoiceResult.Error(VoiceErrorCode.VOICE_PLAYBACK_FAILED, e.message ?: "Error"))
                    }
                }
            }
        }

        _voiceState.value = VoiceState.IDLE
        request.onAudioEnergy?.invoke(0f)
        request.onComplete?.invoke()
    }

    /**
     * Instantly stops playback and halts active speech provider.
     */
    fun stop() {
        if (_voiceState.value != VoiceState.IDLE) {
            _voiceState.value = VoiceState.STOPPING
        }
        activeJob?.cancel()
        activeJob = null
        currentRequest?.onAudioEnergy?.invoke(0f)
        currentRequest = null
        providerResolver().stop()
        _voiceState.value = VoiceState.IDLE
    }

    fun pause() {
        _voiceState.value = VoiceState.PAUSED
        providerResolver().pause()
    }

    fun resume() {
        providerResolver().resume()
        _voiceState.value = VoiceState.SPEAKING
    }

    fun release() {
        stop()
    }
}
