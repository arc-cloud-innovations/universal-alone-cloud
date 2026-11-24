package com.alone.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech as AndroidTTS
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sin

/**
 * Universal Multilingual Android Text-to-Speech Engine for ALONE + STONE.
 *
 * Responsibilities:
 * - Intelligent language detection and multilingual voice selection (Telugu, English, Hindi, etc.)
 * - Safe Android TextToSpeech initialization with media audio routing
 * - Full Unicode preservation (never corrupts Telugu or Indic script)
 * - Mixed-language speech intelligence without word-by-word voice oscillation
 * - Utterance progress tracking without premature timeout watchdogs
 * - Robust cancellation and queue management
 */
class TextToSpeech(
    private val context: Context,
    private val onInitComplete: (() -> Unit)? = null
) : AndroidTTS.OnInitListener, SpeechProvider {

    companion object {
        private const val TAG = "TextToSpeech"
        private const val MAX_UTTERANCE_CHARS = 3800
    }

    override val name: String = "ANDROID_TTS"

    private var tts: AndroidTTS? = null
    @Volatile
    override var isInitialized: Boolean = false
        private set

    var isTtsEnabled: Boolean = true

    private val mainHandler = Handler(Looper.getMainLooper())
    private val utteranceCounter = AtomicLong(0)
    private val isStopping = AtomicBoolean(false)

    // Pending request if invoked before engine is initialized
    private var pendingRequest: PendingSpeakRequest? = null

    // Callbacks map by utterance ID
    private val activeCallbacks = ConcurrentHashMap<String, UtteranceCallback>()
    private var currentActiveUtteranceId: String? = null

    // Audio energy simulation for UI visualizer waves
    private var energyRunnable: Runnable? = null

    private data class PendingSpeakRequest(
        val text: String,
        val languageTag: String?,
        val onAudioEnergy: ((Float) -> Unit)?,
        val onDone: (() -> Unit)?
    )

    private data class UtteranceCallback(
        val onAudioEnergy: ((Float) -> Unit)?,
        val onDone: (() -> Unit)?,
        val onError: ((Throwable) -> Unit)?
    )

    init {
        try {
            val hasGoogleTts = try {
                context.packageManager.getPackageInfo("com.google.android.tts", 0)
                true
            } catch (e: Exception) {
                false
            }
            tts = if (hasGoogleTts) {
                Log.i(TAG, "Initializing TextToSpeech with com.google.android.tts for comprehensive multilingual support.")
                AndroidTTS(context.applicationContext, this, "com.google.android.tts")
            } else {
                AndroidTTS(context.applicationContext, this)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error instantiating Android TextToSpeech: ${e.message}", e)
            isInitialized = false
        }
    }

    override fun onInit(status: Int) {
        if (status == AndroidTTS.SUCCESS) {
            try {
                // Route audio to STREAM_MUSIC (Media Volume) so responses are clearly audible
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                tts?.setAudioAttributes(audioAttributes)
            } catch (e: Exception) {
                Log.w(TAG, "Could not set TTS AudioAttributes: ${e.message}")
            }

            // Register utterance progress listener once
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    Log.d(TAG, "TTS Utterance started: $utteranceId")
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId != null) {
                        handleUtteranceCompletion(utteranceId, error = null)
                    }
                }

                override fun onError(utteranceId: String?) {
                    if (utteranceId != null) {
                        Log.e(TAG, "TTS Utterance error: $utteranceId")
                        handleUtteranceCompletion(utteranceId, error = RuntimeException("TTS playback error for $utteranceId"))
                    }
                }
            })

            // Set speech parameters for clean, authoritative delivery
            tts?.setSpeechRate(1.02f)
            tts?.setPitch(1.0f)

            isInitialized = true
            Log.i(TAG, "Android Text-to-Speech initialized successfully.")
            onInitComplete?.invoke()

            // Execute pending speak if one was queued prior to init
            pendingRequest?.let { req ->
                pendingRequest = null
                speak(req.text, req.languageTag, req.onAudioEnergy, req.onDone)
            }
        } else {
            Log.e(TAG, "Failed to initialize Android Text-to-Speech (Status: $status)")
            isInitialized = false
            pendingRequest?.onDone?.invoke()
            pendingRequest = null
        }
    }

    /**
     * Backward-compatible public speak method.
     */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        speak(text, null, null, onDone)
    }

    /**
     * Overload accepting explicit language tag.
     */
    fun speak(text: String, languageTag: String?, onDone: (() -> Unit)? = null) {
        speak(text, languageTag, null, onDone)
    }

    /**
     * Full speak implementation supporting language tag and visualizer audio energy.
     */
    fun speak(
        text: String,
        languageTag: String?,
        onAudioEnergy: ((Float) -> Unit)?,
        onDone: (() -> Unit)?
    ) {
        if (!isTtsEnabled || text.isBlank()) {
            onDone?.invoke()
            return
        }

        if (!isInitialized || tts == null) {
            Log.w(TAG, "TTS not ready yet. Queuing utterance: \"${text.take(40)}\"")
            pendingRequest = PendingSpeakRequest(text, languageTag, onAudioEnergy, onDone)
            return
        }

        isStopping.set(false)

        // 1. Text Preprocessing (preserves Unicode, removes markdown, applies pronunciations)
        val preprocessed = SpeechTextPreprocessor.preprocess(text)
        if (preprocessed.isBlank()) {
            onDone?.invoke()
            return
        }

        // 2. Language Detection
        val detection = ResponseLanguageDetector.detectLanguage(
            text = preprocessed,
            userPreference = languageTag
        )

        val segments = detection.segments
        if (segments.isEmpty()) {
            speakSingleUtterance(preprocessed, detection.primaryLanguageTag ?: ResponseLanguageDetector.TAG_ENGLISH_IN, onAudioEnergy, onDone)
            return
        }

        // 3. Sequential Multi-segment Playback for mixed responses
        speakSegmentsSequentially(segments, 0, onAudioEnergy, onDone)
    }

    override fun speak(
        text: String,
        languageTag: String,
        onAudioEnergy: ((Float) -> Unit)?,
        onDone: () -> Unit,
        onError: (Throwable) -> Unit
    ) {
        speak(text, languageTag, onAudioEnergy) { onDone() }
    }

    private fun speakSegmentsSequentially(
        segments: List<LanguageSegment>,
        index: Int,
        onAudioEnergy: ((Float) -> Unit)?,
        onAllDone: (() -> Unit)?
    ) {
        if (isStopping.get() || index >= segments.size) {
            stopAudioEnergySimulation(onAudioEnergy)
            onAllDone?.invoke()
            return
        }

        val segment = segments[index]
        val segText = segment.text.trim()
        if (segText.isBlank()) {
            speakSegmentsSequentially(segments, index + 1, onAudioEnergy, onAllDone)
            return
        }

        speakSingleUtterance(segText, segment.languageTag, onAudioEnergy) {
            if (!isStopping.get()) {
                speakSegmentsSequentially(segments, index + 1, onAudioEnergy, onAllDone)
            } else {
                stopAudioEnergySimulation(onAudioEnergy)
                onAllDone?.invoke()
            }
        }
    }

    private fun speakSingleUtterance(
        text: String,
        languageTag: String,
        onAudioEnergy: ((Float) -> Unit)?,
        onDone: (() -> Unit)?
    ) {
        val engine = tts ?: run {
            onDone?.invoke()
            return
        }

        // Handle chunking if text exceeds Android TTS single utterance buffer limit
        if (text.length > MAX_UTTERANCE_CHARS) {
            val chunks = ResponseLanguageDetector.splitIntoSentences(text)
            val subSegments = chunks.map { LanguageSegment(it, languageTag) }
            speakSegmentsSequentially(subSegments, 0, onAudioEnergy, onDone)
            return
        }

        // 1. Select appropriate voice & locale
        val resolvedVoice = selectVoiceForLanguage(languageTag)
        if (!resolvedVoice) {
            handleUnsupportedLanguage(languageTag, text)
            onDone?.invoke()
            return
        }

        val utteranceId = "alone_tts_${utteranceCounter.incrementAndGet()}_${System.currentTimeMillis()}"
        currentActiveUtteranceId = utteranceId

        activeCallbacks[utteranceId] = UtteranceCallback(
            onAudioEnergy = onAudioEnergy,
            onDone = onDone,
            onError = { onDone?.invoke() }
        )

        // Drive visualizer wave
        startAudioEnergySimulation(onAudioEnergy)

        Log.i(TAG, "Synthesizing utterance [$languageTag] id=$utteranceId: \"${text.take(45)}\"")
        engine.speak(text, AndroidTTS.QUEUE_ADD, null, utteranceId)
    }

    /**
     * Resolves and assigns the most suitable installed voice for the requested BCP-47 tag.
     */
    fun selectVoiceForLanguage(languageTag: String): Boolean {
        val engine = tts ?: return false
        val locale = Locale.forLanguageTag(languageTag)

        val availability = engine.isLanguageAvailable(locale)
        if (availability < AndroidTTS.LANG_AVAILABLE) {
            // Check language-only fallback (e.g. "te" if "te-IN" check had missing country data)
            val langOnlyLocale = Locale(locale.language)
            val langOnlyAvailability = engine.isLanguageAvailable(langOnlyLocale)
            if (langOnlyAvailability < AndroidTTS.LANG_AVAILABLE) {
                return false
            }
        }

        // Find best matching voice in engine.voices
        try {
            val voices = engine.voices
            if (!voices.isNullOrEmpty()) {
                val candidateVoices = voices.filter { v ->
                    v.locale.language.equals(locale.language, ignoreCase = true)
                }

                if (candidateVoices.isNotEmpty()) {
                    val matchingCountryVoice = candidateVoices.firstOrNull {
                        it.locale.country.equals(locale.country, ignoreCase = true) && !it.isNetworkConnectionRequired
                    } ?: candidateVoices.firstOrNull {
                        it.locale.country.equals(locale.country, ignoreCase = true)
                    } ?: candidateVoices.firstOrNull { !it.isNetworkConnectionRequired }
                      ?: candidateVoices.first()

                    engine.voice = matchingCountryVoice
                    Log.d(TAG, "Assigned voice ${matchingCountryVoice.name} for $languageTag")
                    return true
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Exception querying voices: ${e.message}")
        }

        // Fallback to setting language by Locale
        val res = engine.setLanguage(locale)
        return res >= AndroidTTS.LANG_AVAILABLE
    }

    override fun isLanguageSupported(languageTag: String): Boolean {
        val engine = tts ?: return false
        val locale = Locale.forLanguageTag(languageTag)
        val avail = engine.isLanguageAvailable(locale)
        return avail >= AndroidTTS.LANG_AVAILABLE
    }

    private fun handleUnsupportedLanguage(languageTag: String, text: String) {
        val langName = when (languageTag.lowercase()) {
            "te-in", "te" -> "Telugu"
            "hi-in", "hi" -> "Hindi"
            "ta-in", "ta" -> "Tamil"
            "kn-in", "kn" -> "Kannada"
            "ml-in", "ml" -> "Malayalam"
            "bn-in", "bn" -> "Bengali"
            "mr-in", "mr" -> "Marathi"
            "gu-in", "gu" -> "Gujarati"
            "pa-in", "pa" -> "Punjabi"
            "ur-in", "ur" -> "Urdu"
            else -> languageTag
        }

        Log.w(
            TAG,
            "$langName voice data is not available on this device. " +
            "Please install a $langName-capable speech voice in Android Text-to-speech settings. " +
            "Preserving original response in chat without silent English substitution."
        )
    }

    private fun handleUtteranceCompletion(utteranceId: String, error: Throwable?) {
        val callback = activeCallbacks.remove(utteranceId) ?: return
        if (currentActiveUtteranceId == utteranceId) {
            currentActiveUtteranceId = null
        }

        mainHandler.post {
            if (error != null) {
                callback.onError?.invoke(error)
            } else {
                callback.onDone?.invoke()
            }
        }
    }

    override fun stop() {
        isStopping.set(true)
        pendingRequest = null
        tts?.stop()
        stopAudioEnergySimulation(null)
        val callbacks = activeCallbacks.values.toList()
        activeCallbacks.clear()
        currentActiveUtteranceId = null
        callbacks.forEach { cb ->
            mainHandler.post { cb.onDone?.invoke() }
        }
    }

    override fun release() {
        stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }

    val isSpeaking: Boolean
        get() = tts?.isSpeaking == true

    private fun startAudioEnergySimulation(onEnergy: ((Float) -> Unit)?) {
        if (onEnergy == null) return
        stopAudioEnergySimulation(onEnergy)

        var step = 0
        val r = object : Runnable {
            override fun run() {
                if (!isSpeaking && currentActiveUtteranceId == null) {
                    onEnergy(0f)
                    return
                }
                step++
                val simulatedRms = 0.35f + (sin(step * 0.45) * 0.45f).toFloat().coerceIn(0f, 0.55f)
                onEnergy(simulatedRms)
                mainHandler.postDelayed(this, 60L)
            }
        }
        energyRunnable = r
        mainHandler.post(r)
    }

    private fun stopAudioEnergySimulation(onEnergy: ((Float) -> Unit)?) {
        energyRunnable?.let { mainHandler.removeCallbacks(it) }
        energyRunnable = null
        onEnergy?.invoke(0f)
    }
}
