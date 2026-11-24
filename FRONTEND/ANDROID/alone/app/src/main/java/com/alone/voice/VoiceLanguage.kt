package com.alone.voice

/**
 * Supported spoken languages for the ALONE Natural Voice System.
 */
enum class VoiceLanguage {
    ENGLISH,
    TELUGU,
    HINDI,
    TAMIL,
    KANNADA,
    MALAYALAM,
    BENGALI,
    MARATHI,
    GUJARATI,
    PUNJABI,
    URDU,
    MIXED;

    val tag: String
        get() = when (this) {
            ENGLISH -> "en-IN"
            TELUGU -> "te-IN"
            HINDI -> "hi-IN"
            TAMIL -> "ta-IN"
            KANNADA -> "kn-IN"
            MALAYALAM -> "ml-IN"
            BENGALI -> "bn-IN"
            MARATHI -> "mr-IN"
            GUJARATI -> "gu-IN"
            PUNJABI -> "pa-IN"
            URDU -> "ur-IN"
            MIXED -> "en-IN+te-IN"
        }

    companion object {
        fun fromPreference(pref: String?): VoiceLanguage? {
            val upper = pref?.trim()?.uppercase() ?: return null
            return when {
                upper in listOf("ENGLISH", "EN", "EN-IN", "EN-US") -> ENGLISH
                upper in listOf("TELUGU", "TE", "TE-IN") -> TELUGU
                upper in listOf("HINDI", "HI", "HI-IN") -> HINDI
                upper in listOf("TAMIL", "TA", "TA-IN") -> TAMIL
                upper in listOf("KANNADA", "KN", "KN-IN") -> KANNADA
                upper in listOf("MALAYALAM", "ML", "ML-IN") -> MALAYALAM
                upper in listOf("BENGALI", "BN", "BN-IN") -> BENGALI
                upper in listOf("MARATHI", "MR", "MR-IN") -> MARATHI
                upper in listOf("GUJARATI", "GU", "GU-IN") -> GUJARATI
                upper in listOf("PUNJABI", "PA", "PA-IN") -> PUNJABI
                upper in listOf("URDU", "UR", "UR-IN") -> URDU
                upper in listOf("MIXED", "ENGLISH + TELUGU", "ENGLISH_TELUGU") -> MIXED
                else -> null
            }
        }

        fun fromLanguageTag(tag: String?): VoiceLanguage {
            val lower = tag?.trim()?.lowercase() ?: return ENGLISH
            return when {
                lower.startsWith("te") -> TELUGU
                lower.startsWith("hi") -> HINDI
                lower.startsWith("ta") -> TAMIL
                lower.startsWith("kn") -> KANNADA
                lower.startsWith("ml") -> MALAYALAM
                lower.startsWith("bn") -> BENGALI
                lower.startsWith("mr") -> MARATHI
                lower.startsWith("gu") -> GUJARATI
                lower.startsWith("pa") -> PUNJABI
                lower.startsWith("ur") -> URDU
                lower.contains("+") -> MIXED
                else -> ENGLISH
            }
        }
    }
}
