package com.alone.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech as AndroidTTS
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.sin

/**
 * Native Android Text-to-Speech Provider.
 * Discovers and configures installed voices with preference for Indian English (en-IN)
 * and Indian Telugu (te-IN), seamless phonetic Telish fallback when native Telugu
 * voice data is absent, transient audio focus management, and robust non-blocking speech execution.
 */
class AndroidTtsProvider(
    private val context: Context
) : VoiceProvider, AndroidTTS.OnInitListener {

    override val name: String = "ANDROID_TTS"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: Any? = null

    private var tts: AndroidTTS? = null

    @Volatile
    override var isInitialized: Boolean = false
        private set

    private val initLock = Any()
    private var initDeferred = CompletableDeferred<VoiceResult>()

    private var energyRunnable: Runnable? = null

    private var detectedEnglishVoice: Voice? = null
    private var detectedTeluguVoice: Voice? = null
    private var isEnglishSupported: Boolean = false
    private var isTeluguSupported: Boolean = false

    private var currentUtteranceId: String? = null

    init {
        initTtsEngine()
    }

    private fun initTtsEngine() {
        synchronized(initLock) {
            try {
                if (initDeferred.isCompleted) {
                    initDeferred = CompletableDeferred()
                }
                val hasGoogleTts = try {
                    context.packageManager.getPackageInfo("com.google.android.tts", 0)
                    true
                } catch (e: Exception) {
                    false
                }
                tts = if (hasGoogleTts) {
                    VoiceLogger.tts("Initializing AndroidTTS using com.google.android.tts engine for rich multilingual voice support.")
                    AndroidTTS(context.applicationContext, this, "com.google.android.tts")
                } else {
                    AndroidTTS(context.applicationContext, this)
                }
            } catch (e: Exception) {
                VoiceLogger.error("TTS", "Exception creating AndroidTTS instance: ${e.message}")
                isInitialized = false
                if (!initDeferred.isCompleted) {
                    initDeferred.complete(
                        VoiceResult.Error(VoiceErrorCode.VOICE_INITIALIZATION_FAILED, e.message ?: "Init failed")
                    )
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == AndroidTTS.SUCCESS) {
            isInitialized = true
            try {
                // USAGE_MEDIA ensures audio routes cleanly to STREAM_MUSIC (Media Volume)
                // rather than USAGE_ASSISTANT which is muted on many OEM skins when out-of-session.
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                tts?.setAudioAttributes(audioAttributes)
            } catch (e: Exception) {
                VoiceLogger.error("TTS", "Could not set TTS AudioAttributes: ${e.message}")
            }
            discoverVoices()
            VoiceLogger.tts("AndroidTtsProvider initialized successfully. (en-IN: $isEnglishSupported, te-IN: $isTeluguSupported, voice: ${detectedTeluguVoice?.name ?: "fallback"})")
            synchronized(initLock) {
                if (!initDeferred.isCompleted) {
                    initDeferred.complete(VoiceResult.Success("Android TTS Initialized"))
                }
            }
        } else {
            isInitialized = false
            VoiceLogger.error("TTS", "AndroidTtsProvider initialization failed with status: $status")
            synchronized(initLock) {
                if (!initDeferred.isCompleted) {
                    initDeferred.complete(
                        VoiceResult.Error(
                            VoiceErrorCode.VOICE_INITIALIZATION_FAILED,
                            "Android TTS initialization failed with status $status"
                        )
                    )
                }
            }
        }
    }

    override suspend fun initialize(): VoiceResult {
        if (isInitialized && tts != null) return VoiceResult.Success("Already Initialized")
        val deferred = synchronized(initLock) {
            if (tts == null) {
                initTtsEngine()
            }
            initDeferred
        }
        return try {
            withTimeoutOrNull(3500L) {
                deferred.await()
            } ?: run {
                VoiceLogger.error("TTS", "AndroidTtsProvider initialization timed out after 3500ms.")
                VoiceResult.Error(VoiceErrorCode.VOICE_INITIALIZATION_FAILED, "TTS init timed out")
            }
        } catch (e: Exception) {
            VoiceLogger.error("TTS", "Error awaiting TTS init: ${e.message}")
            VoiceResult.Error(VoiceErrorCode.VOICE_INITIALIZATION_FAILED, e.message ?: "Error")
        }
    }

    private fun discoverVoices() {
        val engine = tts ?: return

        // 1. Discover English
        val enInLocale = Locale("en", "IN")
        val enCandidates = listOf(enInLocale, Locale.forLanguageTag("en-IN"), Locale.US, Locale.UK)
        isEnglishSupported = enCandidates.any { engine.isLanguageAvailable(it) >= AndroidTTS.LANG_AVAILABLE }

        // 2. Discover Telugu across all valid standard tags
        val teCandidates = listOf(
            Locale.forLanguageTag("te-IN"),
            Locale("te", "IN"),
            Locale("te")
        )
        isTeluguSupported = teCandidates.any { engine.isLanguageAvailable(it) >= AndroidTTS.LANG_AVAILABLE }

        // 3. Inspect voice objects for high-quality male / regional profiles
        try {
            val voices = engine.voices
            if (!voices.isNullOrEmpty()) {
                val offlineVoices = voices.filter { voice ->
                    val features = voice.features
                    !voice.isNetworkConnectionRequired &&
                        (features == null || !features.contains(AndroidTTS.Engine.KEY_FEATURE_NOT_INSTALLED))
                }

                // Look for English voices
                val candidateEnVoices = if (offlineVoices.any { it.locale.language == "en" }) offlineVoices else voices.toList()
                detectedEnglishVoice = candidateEnVoices.firstOrNull {
                    it.locale.country.equals("IN", ignoreCase = true) && it.name.contains("male", ignoreCase = true)
                } ?: candidateEnVoices.firstOrNull { it.locale.country.equals("IN", ignoreCase = true) }
                  ?: candidateEnVoices.firstOrNull { it.locale.language == "en" }

                // Look for Telugu voices: Offline preferred, but retain network/cloud voices as Google TTS frequently streams Indian regional languages
                detectedTeluguVoice = offlineVoices.firstOrNull {
                    it.locale.language.equals("te", ignoreCase = true)
                } ?: voices.firstOrNull {
                    it.locale.language.equals("te", ignoreCase = true) ||
                        it.locale.toLanguageTag().startsWith("te", ignoreCase = true) ||
                        it.name.contains("te-in", ignoreCase = true) ||
                        it.name.contains("telugu", ignoreCase = true)
                }

                if (detectedTeluguVoice != null) {
                    isTeluguSupported = true
                }
            }
        } catch (e: Exception) {
            VoiceLogger.tts("Voices query exception (using standard locale selection): ${e.message}")
        }
    }

    override fun supports(language: VoiceLanguage): Boolean {
        val engine = tts ?: return false
        if (language == VoiceLanguage.ENGLISH) return isEnglishSupported
        if (language == VoiceLanguage.TELUGU) return isTeluguSupported
        val locale = Locale.forLanguageTag(language.tag)
        val res = engine.isLanguageAvailable(locale)
        return res >= AndroidTTS.LANG_AVAILABLE || engine.isLanguageAvailable(Locale(locale.language)) >= AndroidTTS.LANG_AVAILABLE
    }

    private fun requestTransientAudioFocus(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                audioFocusRequest = req
                audioManager?.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                audioManager?.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (e: Exception) {
            VoiceLogger.tts("Transient audio focus request warning: ${e.message}")
            true
        }
    }

    private fun releaseAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                (audioFocusRequest as? AudioFocusRequest)?.let {
                    audioManager?.abandonAudioFocusRequest(it)
                }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager?.abandonAudioFocus(null)
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    override suspend fun speak(
        text: String,
        language: VoiceLanguage,
        profile: AloneVoiceProfile,
        onAudioEnergy: ((Float) -> Unit)?,
        onComplete: (() -> Unit)?
    ): VoiceResult {
        if (!isInitialized || tts == null) {
            VoiceLogger.tts("TTS not initialized yet. Awaiting initialization before synthesis...")
            initialize()
            if (!isInitialized || tts == null) {
                onComplete?.invoke()
                return VoiceResult.Error(
                    VoiceErrorCode.VOICE_INITIALIZATION_FAILED,
                    "Android TTS engine could not be initialized"
                )
            }
        }

        val engine = tts ?: run {
            onComplete?.invoke()
            return VoiceResult.Error(
                VoiceErrorCode.VOICE_INITIALIZATION_FAILED,
                "TTS engine instance is null"
            )
        }

        // Configure voice parameters according to profile
        try {
            engine.setSpeechRate(profile.clampedSpeakingRate())
            engine.setPitch(profile.clampedPitch())
        } catch (e: Exception) {
            VoiceLogger.tts("Voice parameter config warning: ${e.message}")
        }

        val targetLocale = profile.getLocaleFor(language)
        var effectiveLocale = targetLocale
        var textToSpeak = text
        var voiceAssigned = false

        fun isVoiceUsable(voice: Voice): Boolean {
            val features = voice.features
            return features == null || !features.contains(AndroidTTS.Engine.KEY_FEATURE_NOT_INSTALLED)
        }

        // 1. Direct assignment for detected Telugu voice
        if (language == VoiceLanguage.TELUGU && detectedTeluguVoice != null && isVoiceUsable(detectedTeluguVoice!!)) {
            try {
                engine.voice = detectedTeluguVoice
                voiceAssigned = true
                VoiceLogger.tts("Directly assigned detected Telugu voice ${detectedTeluguVoice?.name}")
            } catch (e: Exception) {
                VoiceLogger.tts("Failed to assign detected Telugu voice: ${e.message}")
            }
        }

        // Select compatible installed voice from engine voices
        try {
            val voices = engine.voices
            if (!voices.isNullOrEmpty()) {
                val candidateVoices = voices.filter { v ->
                    v.locale.language.equals(targetLocale.language, ignoreCase = true) && isVoiceUsable(v)
                }
                if (candidateVoices.isNotEmpty()) {
                    val matchingVoice = candidateVoices.firstOrNull {
                        it.locale.country.equals(targetLocale.country, ignoreCase = true) && !it.isNetworkConnectionRequired
                    } ?: candidateVoices.firstOrNull {
                        it.locale.country.equals(targetLocale.country, ignoreCase = true)
                    } ?: candidateVoices.firstOrNull { !it.isNetworkConnectionRequired }
                      ?: candidateVoices.first()

                    engine.voice = matchingVoice
                    voiceAssigned = true
                    VoiceLogger.tts("Assigned native voice " + matchingVoice.name + " for " + targetLocale.toLanguageTag())
                }
            }
        } catch (e: Exception) {
            VoiceLogger.tts("Voice assignment exception: " + e.message)
        }

        if (!voiceAssigned) {
            val res = engine.setLanguage(targetLocale)
            if (res >= AndroidTTS.LANG_AVAILABLE) {
                voiceAssigned = true
            } else {
                val langOnly = Locale(targetLocale.language)
                val langRes = engine.setLanguage(langOnly)
                if (langRes >= AndroidTTS.LANG_AVAILABLE) {
                    voiceAssigned = true
                }
            }
        }

        // Phonetic Telish fallback when native Telugu TTS voice pack is not yet installed
        if (!voiceAssigned && language == VoiceLanguage.TELUGU && TeluguTransliterator.hasTeluguChars(text)) {
            val transliterated = TeluguTransliterator.transliterate(text)
            if (transliterated.isNotBlank()) {
                textToSpeak = transliterated
                effectiveLocale = profile.englishLocale
                if (detectedEnglishVoice != null && isVoiceUsable(detectedEnglishVoice!!)) {
                    try {
                        engine.voice = detectedEnglishVoice
                        voiceAssigned = true
                    } catch (_: Exception) {}
                }
                if (!voiceAssigned) {
                    val enRes = engine.setLanguage(effectiveLocale)
                    if (enRes >= AndroidTTS.LANG_AVAILABLE) {
                        voiceAssigned = true
                    }
                }
                VoiceLogger.tts("Native te-IN TTS voice unavailable; using phonetic Telish fallback on ${effectiveLocale.toLanguageTag()}.")
            }
        }

        if (!voiceAssigned && language != VoiceLanguage.ENGLISH) {
            VoiceLogger.error(
                "TTS",
                language.name + " voice data is not available on this device. " +
                "Please install a " + language.name + "-capable speech voice in Android Text-to-speech settings. " +
                "Preserving original response in chat without silent English substitution."
            )
            onComplete?.invoke()
            return VoiceResult.Error(
                VoiceErrorCode.VOICE_LANGUAGE_UNAVAILABLE,
                language.name + " voice data is not installed on this device"
            )
        }

        stop()

        val utteranceId = "alone_${System.currentTimeMillis()}_${(1000..9999).random()}"
        currentUtteranceId = utteranceId
        var callbackInvoked = false

        // Request audio focus to duck other audio while speaking
        requestTransientAudioFocus()

        // Simulate audio energy pulses to drive visualizer wave during speech
        startAudioEnergySimulation(onAudioEnergy)

        val invokeComplete = {
            if (!callbackInvoked) {
                callbackInvoked = true
                stopAudioEnergySimulation(onAudioEnergy)
                releaseAudioFocus()
                currentUtteranceId = null
                mainHandler.post { onComplete?.invoke() }
            }
        }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                VoiceLogger.tts("Started speaking (" + language + ", locale=" + targetLocale.toLanguageTag() + "): " + textToSpeak.take(35))
            }

            override fun onDone(id: String?) {
                if (id == utteranceId) {
                    invokeComplete()
                }
            }

            override fun onError(id: String?) {
                if (id == utteranceId) {
                    VoiceLogger.error("TTS", "Error speaking utterance: $id")
                    invokeComplete()
                }
            }
        })

        // Safety watchdog: ensure completion callback is always triggered even if TTS engine hangs
        val wordCount = textToSpeak.trim().split(Regex("""\s+""")).size
        val durationMs = (wordCount * 550L + 5000L).coerceIn(4000L, 120000L)
        mainHandler.postDelayed({
            if (!callbackInvoked && currentUtteranceId == utteranceId) {
                VoiceLogger.tts("TTS safety watchdog fired after ${durationMs}ms.")
                invokeComplete()
            }
        }, durationMs)

        val params = Bundle().apply {
            putInt(AndroidTTS.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            putFloat(AndroidTTS.Engine.KEY_PARAM_VOLUME, 1.0f)
        }

        VoiceLogger.tts("AndroidTtsProvider synthesizing (" + targetLocale.toLanguageTag() + "): " + textToSpeak)

        try {
            val status = engine.speak(textToSpeak, AndroidTTS.QUEUE_FLUSH, params, utteranceId)
            if (status != AndroidTTS.SUCCESS) {
                VoiceLogger.error("TTS", "engine.speak failed with status $status for " + targetLocale.toLanguageTag())
                invokeComplete()
                return VoiceResult.Error(VoiceErrorCode.VOICE_PLAYBACK_FAILED, "engine.speak failed with status $status")
            }
        } catch (e: Exception) {
            VoiceLogger.error("TTS", "Exception in engine.speak: ${e.message}")
            invokeComplete()
            return VoiceResult.Error(VoiceErrorCode.VOICE_PLAYBACK_FAILED, e.message ?: "engine.speak exception")
        }

        return VoiceResult.Success("Speaking started")
    }

    private fun startAudioEnergySimulation(onAudioEnergy: ((Float) -> Unit)?) {
        stopAudioEnergySimulation(onAudioEnergy)
        if (onAudioEnergy == null) return

        var tick = 0
        energyRunnable = object : Runnable {
            override fun run() {
                if (isSpeaking()) {
                    val simulatedRms = (4.0f + (sin(tick * 0.45f) * 3.2f)).coerceIn(1.0f, 8.5f)
                    onAudioEnergy(simulatedRms)
                    tick++
                    mainHandler.postDelayed(this, 60L)
                } else {
                    onAudioEnergy(0f)
                }
            }
        }
        mainHandler.post(energyRunnable!!)
    }

    private fun stopAudioEnergySimulation(onAudioEnergy: ((Float) -> Unit)?) {
        energyRunnable?.let { mainHandler.removeCallbacks(it) }
        energyRunnable = null
        onAudioEnergy?.invoke(0f)
    }

    override fun stop() {
        stopAudioEnergySimulation(null)
        releaseAudioFocus()
        currentUtteranceId = null
        try {
            tts?.stop()
        } catch (e: Exception) {
            VoiceLogger.tts("Error stopping TTS: ${e.message}")
        }
    }

    override fun pause() {
        stop()
    }

    override fun resume() {
        // Android TTS does not natively support pause/resume; resume operates as ready state
    }

    override fun isSpeaking(): Boolean {
        return tts?.isSpeaking == true
    }

    override fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (e: Exception) {}
        tts = null
        isInitialized = false
    }

    fun getDetectedEnglishVoiceName(): String = detectedEnglishVoice?.name ?: "System Default (en-IN/en)"
    fun getDetectedTeluguVoiceName(): String = detectedTeluguVoice?.name ?: if (isTeluguSupported) "System Default (te-IN)" else "Not Installed (Install te-IN in Android TTS)"
    fun isTeluguInstalled(): Boolean = isTeluguSupported

    fun refreshVoices() {
        if (isInitialized && tts != null) {
            discoverVoices()
        }
    }
}
