package com.alone.voice

import com.alone.speech.ResponseLanguageDetector

/**
 * Represents a segmented chunk of speech paired with its detected target language.
 */
data class SpeechSegment(
    val text: String,
    val language: VoiceLanguage
)

/**
 * Unicode script-based language detector and segmentation engine.
 * Supports Telugu, English, Hindi, Tamil, Kannada, Malayalam, Bengali, Marathi,
 * Gujarati, Punjabi, Urdu, and bilingual mixed sentences.
 */
object VoiceLanguageDetector {

    fun isTeluguChar(c: Char): Boolean = ResponseLanguageDetector.isTeluguChar(c)
    fun isLatinChar(c: Char): Boolean = ResponseLanguageDetector.isLatinChar(c)

    /**
     * Determines the effective VoiceLanguage for given text.
     */
    fun detectLanguage(text: String): VoiceLanguage {
        if (text.isBlank()) return VoiceLanguage.ENGLISH

        val result = ResponseLanguageDetector.detectLanguage(text)
        val primary = result.primaryLanguageTag ?: ResponseLanguageDetector.TAG_ENGLISH_IN

        val hasTelugu = text.any { isTeluguChar(it) }
        val hasLatin = text.any { isLatinChar(it) }

        return when {
            hasTelugu && hasLatin -> VoiceLanguage.MIXED
            primary.startsWith("te") -> VoiceLanguage.TELUGU
            primary.startsWith("hi") -> VoiceLanguage.HINDI
            primary.startsWith("ta") -> VoiceLanguage.TAMIL
            primary.startsWith("kn") -> VoiceLanguage.KANNADA
            primary.startsWith("ml") -> VoiceLanguage.MALAYALAM
            primary.startsWith("bn") -> VoiceLanguage.BENGALI
            primary.startsWith("mr") -> VoiceLanguage.MARATHI
            primary.startsWith("gu") -> VoiceLanguage.GUJARATI
            primary.startsWith("pa") -> VoiceLanguage.PUNJABI
            primary.startsWith("ur") -> VoiceLanguage.URDU
            else -> VoiceLanguage.ENGLISH
        }
    }

    /**
     * Segments mixed-language sentences into sequential language-specific chunks.
     * Consecutive tokens or sentences belonging to the same language are merged with appropriate spacing.
     */
    fun segment(text: String): List<SpeechSegment> {
        val normalized = text.trim()
        if (normalized.isBlank()) return emptyList()

        val overallLang = detectLanguage(normalized)
        if (overallLang != VoiceLanguage.MIXED) {
            return listOf(SpeechSegment(normalized, overallLang))
        }

        // Tokenize words while tracking whitespace and punctuation
        val tokens = tokenize(normalized)
        if (tokens.isEmpty()) return listOf(SpeechSegment(normalized, VoiceLanguage.ENGLISH))

        val segments = mutableListOf<SpeechSegment>()
        var currentLanguage: VoiceLanguage? = null
        val currentBuffer = StringBuilder()

        for (token in tokens) {
            val tokenLang = detectTokenLanguage(token)

            if (tokenLang == null) {
                // Neutral token (punctuation, spaces, numbers) -> attach to current buffer if exists
                currentBuffer.append(token)
            } else if (currentLanguage == null) {
                currentLanguage = tokenLang
                currentBuffer.append(token)
            } else if (currentLanguage == tokenLang) {
                currentBuffer.append(token)
            } else {
                // Language switched: flush current buffer
                val segmentText = currentBuffer.toString().trim()
                if (segmentText.isNotBlank()) {
                    segments.add(SpeechSegment(segmentText, currentLanguage))
                }
                currentBuffer.clear()
                currentLanguage = tokenLang
                currentBuffer.append(token)
            }
        }

        // Flush remaining buffer
        if (currentBuffer.isNotBlank() && currentLanguage != null) {
            val segmentText = currentBuffer.toString().trim()
            if (segmentText.isNotBlank()) {
                segments.add(SpeechSegment(segmentText, currentLanguage))
            }
        }

        return if (segments.isEmpty()) {
            listOf(SpeechSegment(normalized, VoiceLanguage.ENGLISH))
        } else {
            segments.filter { it.text.isNotBlank() }
        }
    }

    /**
     * Tokenizes a string into words, whitespace, and punctuation units.
     */
    private fun tokenize(text: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var lastType: Int? = null // 1: word, 2: space, 3: punctuation

        for (c in text) {
            val type = when {
                c.isWhitespace() -> 2
                isTeluguChar(c) || isLatinChar(c) || c.isDigit() -> 1
                else -> 3
            }

            if (lastType != null && lastType != type) {
                if (current.isNotEmpty()) {
                    result.add(current.toString())
                    current.clear()
                }
            }
            current.append(c)
            lastType = type
        }

        if (current.isNotEmpty()) {
            result.add(current.toString())
        }
        return result
    }

    private fun detectTokenLanguage(token: String): VoiceLanguage? {
        var hasTelugu = false
        var hasLatin = false

        for (c in token) {
            if (isTeluguChar(c)) hasTelugu = true
            if (isLatinChar(c)) hasLatin = true
        }

        return when {
            hasTelugu -> VoiceLanguage.TELUGU
            hasLatin -> VoiceLanguage.ENGLISH
            else -> null
        }
    }
}
