package com.alone.voice

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class VoiceDiagnostics(
    val provider: String,
    val language: String,
    val locale: String,
    val detectedVoice: String,
    val state: String,
    val isInitialized: Boolean,
    val isTeluguAvailable: Boolean,
    val lastError: String? = null
)

/**
 * Unified, single entry point for all speech synthesis in ALONE.
 * Manages provider routing, language detection, voice profiles, playback coordination,
 * and audio energy synchronization with the Liquid Intelligence visualizer.
 */
class VoiceManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "VoiceManager"

        @Volatile
        private var instance: VoiceManager? = null

        fun getInstance(context: Context): VoiceManager {
            return instance ?: synchronized(this) {
                instance ?: VoiceManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main)
    val settingsRepository = VoiceSettingsRepository(context)

    // Providers
    val androidTtsProvider = AndroidTtsProvider(context)
    val cloudTtsProvider = CloudTtsProvider()
    val localTtsProvider = LocalTtsProvider()

    // Active Profile
    var activeProfile = AloneVoiceProfile()
        private set

    // Playback Controller
    val playbackController = VoicePlaybackController(
        providerResolver = { getActiveProvider() },
        profileResolver = { activeProfile }
    )

    val voiceState: StateFlow<VoiceState> = playbackController.voiceState

    private var activeLanguagePreference: String = "AUTO"
    private var lastSpokenLanguage: VoiceLanguage = VoiceLanguage.ENGLISH
    private var lastErrorReason: String? = null

    init {
        scope.launch {
            // Initialize primary provider
            androidTtsProvider.initialize()

            // Observe settings flow to keep profile synchronized
            settingsRepository.voiceSettingsFlow.collect { settings ->
                activeProfile = settings.toVoiceProfile()
                activeLanguagePreference = settings.voiceLanguage
                isTtsEnabled = settings.voiceEnabled
            }
        }
    }

    /**
     * Resolves the active VoiceProvider based on configuration.
     */
    fun getActiveProvider(): VoiceProvider {
        // Defaults to Android System TTS unless cloud/local are actively configured and ready
        return when {
            cloudTtsProvider.isInitialized -> cloudTtsProvider
            localTtsProvider.isInitialized -> localTtsProvider
            else -> androidTtsProvider
        }
    }

    var isTtsEnabled: Boolean = true

    /**
     * Primary speech invocation.
     */
    fun speak(
        text: String,
        priority: SpeechPriority = SpeechPriority.USER_INTERACTION,
        onAudioEnergy: ((Float) -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    ) {
        speak(text, null, priority, onAudioEnergy, onComplete)
    }

    /**
     * Primary speech invocation with explicit language override.
     */
    fun speak(
        text: String,
        explicitLanguage: VoiceLanguage? = null,
        priority: SpeechPriority = SpeechPriority.USER_INTERACTION,
        onAudioEnergy: ((Float) -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    ) {
        if (text.isBlank()) {
            onComplete?.invoke()
            return
        }

        // Notification priority always speaks; user interactions check isTtsEnabled
        if (!isTtsEnabled && priority != SpeechPriority.NOTIFICATION) {
            onComplete?.invoke()
            return
        }

        // Determine effective language:
        val targetLang = explicitLanguage ?: run {
            val pref = VoiceLanguage.fromPreference(activeLanguagePreference)
            if (pref != null && !activeLanguagePreference.equals("AUTO", ignoreCase = true)) {
                pref
            } else {
                VoiceLanguageDetector.detectLanguage(text)
            }
        }

        lastSpokenLanguage = targetLang
        VoiceLogger.voice("VoiceManager speak requested ($targetLang, priority=$priority): \"${text.take(35)}...\"")

        val request = SpeechRequest(
            text = text,
            priority = priority,
            targetLanguage = targetLang,
            onAudioEnergy = onAudioEnergy,
            onComplete = onComplete
        )

        playbackController.speak(request)
    }

    /**
     * Halts all active and queued speech immediately (e.g. on user interruption).
     */
    fun stop() {
        playbackController.stop()
    }

    fun pause() {
        playbackController.pause()
    }

    fun resume() {
        playbackController.resume()
    }

    fun isSpeaking(): Boolean = playbackController.isSpeaking()

    fun currentState(): VoiceState = playbackController.currentState()

    /**
     * Allows dynamic user command updates (e.g. "Speak in Telugu", "Speak in English").
     */
    fun setLanguagePreference(languageName: String) {
        activeLanguagePreference = languageName
        scope.launch {
            settingsRepository.updateVoiceLanguage(languageName)
        }
    }

    /**
     * Plays a test sentence in the requested language.
     */
    fun testVoice(language: VoiceLanguage, onComplete: (() -> Unit)? = null) {
        val testPhrase = when (language) {
            VoiceLanguage.ENGLISH -> "Hello sir. I am ALONE. Your assistant is ready."
            VoiceLanguage.TELUGU -> "నమస్కారం సర్. నేను ALONE. మీ సహాయకుడిగా సిద్ధంగా ఉన్నాను."
            VoiceLanguage.HINDI -> "नमस्ते सर। मैं ALONE हूँ। आपका सहायक तैयार है।"
            VoiceLanguage.TAMIL -> "வணக்கம் சார். நான் ALONE. உங்கள் உதவியாளர் தயார்."
            VoiceLanguage.KANNADA -> "ನಮಸ್ಕಾರ ಸರ್. ನಾನು ALONE. ನಿಮ್ಮ ಸಹಾಯಕ ಸಿದ್ಧನಾಗಿದ್ದೇನೆ."
            VoiceLanguage.MALAYALAM -> "നമസ്കാരം സാർ. ഞാൻ ALONE. നിങ്ങളുടെ അസിസ്റ്റന്റ് തയ്യാറാണ്."
            VoiceLanguage.BENGALI -> "নমস্কার স্যার। আমি ALONE। আপনার সহকারী প্রস্তুত।"
            VoiceLanguage.MARATHI -> "नमस्कार सर. मी ALONE. आपला सहाय्यक तयार आहे."
            VoiceLanguage.GUJARATI -> "નમસ્તે સર. હું ALONE છું. તમારો સહાયક તૈયાર છે."
            VoiceLanguage.PUNJABI -> "ਸਤਿ ਸ੍ਰੀ ਅਕਾਲ ਸਰ. ਮੈਂ ALONE ਹਾਂ. ਤੁਹਾਡਾ ਸਹਾਇਕ ਤਿਆਰ ਹੈ."
            VoiceLanguage.URDU -> "آداب جناب. میں ALONE ہوں. آپ کا معاون تیار ہے."
            VoiceLanguage.MIXED -> "Sir, YouTube open చేశాను. ఇప్పుడు Telugu movies కోసం search చేస్తున్నాను."
        }
        speak(
            text = testPhrase,
            explicitLanguage = language,
            priority = SpeechPriority.USER_INTERACTION,
            onAudioEnergy = null,
            onComplete = onComplete
        )
    }

    /**
     * Returns true if native Telugu (te-IN) TTS voice data is installed/available on this device.
     */
    fun isTeluguVoiceInstalled(): Boolean = androidTtsProvider.isTeluguInstalled()

    /**
     * Re-scans Android TTS engine voices (e.g. after returning from TTS voice data settings).
     */
    fun refreshTtsVoices() {
        androidTtsProvider.refreshVoices()
    }

    /**
     * Returns real-time diagnostic telemetry for settings and debug consoles.
     */
    fun getDiagnostics(): VoiceDiagnostics {
        val provider = getActiveProvider()
        val englishVoice = androidTtsProvider.getDetectedEnglishVoiceName()
        val teluguVoice = androidTtsProvider.getDetectedTeluguVoiceName()
        val isTelugu = androidTtsProvider.isTeluguInstalled()

        return VoiceDiagnostics(
            provider = provider.name,
            language = lastSpokenLanguage.name,
            locale = lastSpokenLanguage.tag,
            detectedVoice = if (lastSpokenLanguage == VoiceLanguage.TELUGU) teluguVoice else englishVoice,
            state = currentState().name,
            isInitialized = provider.isInitialized,
            isTeluguAvailable = isTelugu,
            lastError = lastErrorReason
        )
    }

    fun release() {
        playbackController.release()
        androidTtsProvider.release()
        cloudTtsProvider.release()
        localTtsProvider.release()
    }
}
