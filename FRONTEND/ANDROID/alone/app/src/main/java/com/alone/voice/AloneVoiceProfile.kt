package com.alone.voice

import java.util.Locale

enum class VoiceGender {
    MALE,
    FEMALE
}

enum class VoiceStyle {
    CALM_FUTURISTIC,
    CONFIDENT_NATURAL,
    BALANCED
}

/**
 * Configuration profile defining ALONE's voice personality, pitch, speech rate, and locale bindings.
 * Default characteristics: Calm, deep/warm, intelligent, controlled, slightly futuristic.
 */
data class AloneVoiceProfile(
    val name: String = "ALONE",
    val gender: VoiceGender = VoiceGender.MALE,
    val style: VoiceStyle = VoiceStyle.CALM_FUTURISTIC,
    val language: VoiceLanguage = VoiceLanguage.ENGLISH,
    val englishLocale: Locale = Locale("en", "IN"),
    val teluguLocale: Locale = Locale("te", "IN"),
    val speakingRate: Float = 0.92f,
    val pitch: Float = 0.82f,
    val volume: Float = 1.0f,
    val naturalPauses: Boolean = true,
    val interruptionEnabled: Boolean = true
) {
    fun clampedSpeakingRate(): Float = speakingRate.coerceIn(0.5f, 2.0f)
    fun clampedPitch(): Float = pitch.coerceIn(0.5f, 2.0f)
    fun clampedVolume(): Float = volume.coerceIn(0.0f, 1.0f)

    fun getLocaleFor(lang: VoiceLanguage): Locale = when (lang) {
        VoiceLanguage.TELUGU -> teluguLocale
        VoiceLanguage.ENGLISH -> englishLocale
        VoiceLanguage.HINDI -> Locale("hi", "IN")
        VoiceLanguage.TAMIL -> Locale("ta", "IN")
        VoiceLanguage.KANNADA -> Locale("kn", "IN")
        VoiceLanguage.MALAYALAM -> Locale("ml", "IN")
        VoiceLanguage.BENGALI -> Locale("bn", "IN")
        VoiceLanguage.MARATHI -> Locale("mr", "IN")
        VoiceLanguage.GUJARATI -> Locale("gu", "IN")
        VoiceLanguage.PUNJABI -> Locale("pa", "IN")
        VoiceLanguage.URDU -> Locale("ur", "IN")
        VoiceLanguage.MIXED -> englishLocale
    }
}
