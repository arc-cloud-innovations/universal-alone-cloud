package com.alone.speech

import java.util.Locale

/**
 * Segment of speech text associated with its target BCP-47 language tag.
 */
data class LanguageSegment(
    val text: String,
    val languageTag: String,
    val confidence: Float = 1.0f,
    val isMixedContent: Boolean = false
)

/**
 * Structured language detection result.
 */
data class LanguageDetectionResult(
    val primaryLanguageTag: String?,
    val segments: List<LanguageSegment>,
    val confidence: Float,
    val requiresUserPreference: Boolean
)

/**
 * Universal Multilingual Response Language Detector for ALONE + STONE.
 *
 * Accurately detects language, script, and mixed-language structures across:
 * Telugu (te-IN), English (en-IN), Hindi (hi-IN), Tamil (ta-IN), Kannada (kn-IN),
 * Malayalam (ml-IN), Bengali (bn-IN), Marathi (mr-IN), Gujarati (gu-IN),
 * Punjabi (pa-IN), Urdu (ur-IN), and other TTS-supported locales.
 */
object ResponseLanguageDetector {

    const val TAG_TELUGU = "te-IN"
    const val TAG_ENGLISH_IN = "en-IN"
    const val TAG_ENGLISH_US = "en-US"
    const val TAG_HINDI = "hi-IN"
    const val TAG_TAMIL = "ta-IN"
    const val TAG_KANNADA = "kn-IN"
    const val TAG_MALAYALAM = "ml-IN"
    const val TAG_BENGALI = "bn-IN"
    const val TAG_MARATHI = "mr-IN"
    const val TAG_GUJARATI = "gu-IN"
    const val TAG_PUNJABI = "pa-IN"
    const val TAG_URDU = "ur-IN"

    // Unicode Script Ranges
    fun isTeluguChar(c: Char): Boolean = c in '\u0C00'..'\u0C7F'
    fun isDevanagariChar(c: Char): Boolean = c in '\u0900'..'\u097F'
    fun isTamilChar(c: Char): Boolean = c in '\u0B80'..'\u0BFF'
    fun isKannadaChar(c: Char): Boolean = c in '\u0C80'..'\u0CFF'
    fun isMalayalamChar(c: Char): Boolean = c in '\u0D00'..'\u0D7F'
    fun isBengaliChar(c: Char): Boolean = c in '\u0980'..'\u09FF'
    fun isGujaratiChar(c: Char): Boolean = c in '\u0A80'..'\u0AFF'
    fun isGurmukhiChar(c: Char): Boolean = c in '\u0A00'..'\u0A7F'
    fun isArabicOrUrduChar(c: Char): Boolean =
        (c in '\u0600'..'\u06FF') || (c in '\u0750'..'\u077F') ||
        (c in '\uFB50'..'\uFDFF') || (c in '\uFE70'..'\uFEFF')
    fun isLatinChar(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z')

    /**
     * Detects language using the priority strategy:
     * 1. Explicit user preference (unless AUTO or empty)
     * 2. STONE response language metadata
     * 3. Unicode script detection
     * 4. Device locale fallback
     */
    fun detectLanguage(
        text: String,
        userPreference: String? = null,
        stoneMetadataLanguage: String? = null
    ): LanguageDetectionResult {
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            val fallback = normalizeTag(userPreference) ?: TAG_ENGLISH_IN
            return LanguageDetectionResult(
                primaryLanguageTag = fallback,
                segments = emptyList(),
                confidence = 1.0f,
                requiresUserPreference = false
            )
        }

        // 1. Explicit User Preference
        val normalizedPref = normalizeTag(userPreference)
        if (normalizedPref != null && !userPreference.equals("AUTO", ignoreCase = true)) {
            val segments = segmentText(trimmed, normalizedPref)
            return LanguageDetectionResult(
                primaryLanguageTag = normalizedPref,
                segments = segments,
                confidence = 1.0f,
                requiresUserPreference = false
            )
        }

        // 2. Reliable STONE Response Metadata
        val normalizedMeta = normalizeTag(stoneMetadataLanguage)
        if (normalizedMeta != null) {
            val segments = segmentText(trimmed, normalizedMeta)
            return LanguageDetectionResult(
                primaryLanguageTag = normalizedMeta,
                segments = segments,
                confidence = 0.95f,
                requiresUserPreference = false
            )
        }

        // 3. Script Analysis & Sentence Segmentation
        val sentences = splitIntoSentences(trimmed)
        val segments = mutableListOf<LanguageSegment>()
        val scriptCounts = mutableMapOf<String, Int>()

        for (sentence in sentences) {
            val (sentenceLang, isMixed) = detectSentenceLanguage(sentence)
            scriptCounts[sentenceLang] = (scriptCounts[sentenceLang] ?: 0) + sentence.length
            segments.add(LanguageSegment(sentence, sentenceLang, 0.95f, isMixed))
        }

        // Merge adjacent segments that share the same language tag for seamless playback
        val mergedSegments = mergeAdjacentSegments(segments)

        // Determine primary language
        val dominantTag = scriptCounts.maxByOrNull { it.value }?.key
            ?: detectSingleScript(trimmed)
            ?: resolveDeviceLocaleTag()

        val confidence = if (scriptCounts.isNotEmpty()) 0.92f else 0.5f

        return LanguageDetectionResult(
            primaryLanguageTag = dominantTag,
            segments = mergedSegments,
            confidence = confidence,
            requiresUserPreference = scriptCounts.isEmpty()
        )
    }

    /**
     * Detects the predominant language of a single sentence.
     * Retains Indic sentences with embedded English names (e.g. "Google CEO సుందర్ పిచాయ్")
     * in the Indic language voice to preserve natural speech rhythm.
     */
    private fun detectSentenceLanguage(sentence: String): Pair<String, Boolean> {
        var telugu = 0
        var devanagari = 0
        var tamil = 0
        var kannada = 0
        var malayalam = 0
        var bengali = 0
        var gujarati = 0
        var gurmukhi = 0
        var urdu = 0
        var latin = 0

        for (c in sentence) {
            when {
                isTeluguChar(c) -> telugu++
                isDevanagariChar(c) -> devanagari++
                isTamilChar(c) -> tamil++
                isKannadaChar(c) -> kannada++
                isMalayalamChar(c) -> malayalam++
                isBengaliChar(c) -> bengali++
                isGujaratiChar(c) -> gujarati++
                isGurmukhiChar(c) -> gurmukhi++
                isArabicOrUrduChar(c) -> urdu++
                isLatinChar(c) -> latin++
            }
        }

        // Check Indic scripts first
        val indicMap = mapOf(
            TAG_TELUGU to telugu,
            TAG_HINDI to devanagari,
            TAG_TAMIL to tamil,
            TAG_KANNADA to kannada,
            TAG_MALAYALAM to malayalam,
            TAG_BENGALI to bengali,
            TAG_GUJARATI to gujarati,
            TAG_PUNJABI to gurmukhi,
            TAG_URDU to urdu
        )

        val topIndic = indicMap.maxByOrNull { it.value }
        if (topIndic != null && topIndic.value > 0) {
            val isMixed = latin > 0
            return Pair(topIndic.key, isMixed)
        }

        // If no Indic characters found, default to English
        return Pair(TAG_ENGLISH_IN, false)
    }

    private fun detectSingleScript(text: String): String? {
        for (c in text) {
            when {
                isTeluguChar(c) -> return TAG_TELUGU
                isDevanagariChar(c) -> return TAG_HINDI
                isTamilChar(c) -> return TAG_TAMIL
                isKannadaChar(c) -> return TAG_KANNADA
                isMalayalamChar(c) -> return TAG_MALAYALAM
                isBengaliChar(c) -> return TAG_BENGALI
                isGujaratiChar(c) -> return TAG_GUJARATI
                isGurmukhiChar(c) -> return TAG_PUNJABI
                isArabicOrUrduChar(c) -> return TAG_URDU
                isLatinChar(c) -> return TAG_ENGLISH_IN
            }
        }
        return null
    }

    private fun segmentText(text: String, primaryTag: String): List<LanguageSegment> {
        val sentences = splitIntoSentences(text)
        return sentences.map { sentence ->
            val (_, isMixed) = detectSentenceLanguage(sentence)
            LanguageSegment(sentence, primaryTag, 1.0f, isMixed)
        }
    }

    /**
     * Splits text into logical sentence units along sentence terminators
     * (. ? ! । newline), while keeping punctuation intact.
     */
    fun splitIntoSentences(text: String): List<String> {
        if (text.isBlank()) return emptyList()

        val result = mutableListOf<String>()
        val current = StringBuilder()

        var i = 0
        while (i < text.length) {
            val c = text[i]
            current.append(c)

            val isTerminator = c in listOf('.', '?', '!', '।', '\n')
            if (isTerminator) {
                // Check if followed by whitespace or end of string
                val isNextWhitespaceOrEnd = (i + 1 >= text.length) || text[i + 1].isWhitespace()
                // Avoid breaking inside common numbers like 3.14 or URLs like google.com
                val isDecimalOrUrl = (c == '.' && i > 0 && i + 1 < text.length &&
                        text[i - 1].isDigit() && text[i + 1].isDigit())

                if (isNextWhitespaceOrEnd && !isDecimalOrUrl) {
                    val s = current.toString().trim()
                    if (s.isNotBlank()) {
                        result.add(s)
                    }
                    current.clear()
                }
            }
            i++
        }

        if (current.isNotBlank()) {
            val s = current.toString().trim()
            if (s.isNotBlank()) {
                result.add(s)
            }
        }

        return if (result.isEmpty()) listOf(text.trim()) else result
    }

    /**
     * Merges adjacent segments that share the same language tag to avoid artificial voice restarts.
     */
    private fun mergeAdjacentSegments(segments: List<LanguageSegment>): List<LanguageSegment> {
        if (segments.size <= 1) return segments

        val merged = mutableListOf<LanguageSegment>()
        var current = segments[0]

        for (i in 1 until segments.size) {
            val next = segments[i]
            if (current.languageTag == next.languageTag) {
                current = LanguageSegment(
                    text = "${current.text} ${next.text}",
                    languageTag = current.languageTag,
                    confidence = (current.confidence + next.confidence) / 2f,
                    isMixedContent = current.isMixedContent || next.isMixedContent
                )
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    /**
     * Normalizes input language names or tags into standard BCP-47 tags.
     */
    fun normalizeTag(input: String?): String? {
        if (input.isNullOrBlank()) return null
        val lower = input.trim().lowercase()
        return when {
            lower in listOf("te", "te-in", "telugu") -> TAG_TELUGU
            lower in listOf("en", "en-in", "english", "english-india", "english_in") -> TAG_ENGLISH_IN
            lower in listOf("en-us", "english-us") -> TAG_ENGLISH_US
            lower in listOf("hi", "hi-in", "hindi") -> TAG_HINDI
            lower in listOf("ta", "ta-in", "tamil") -> TAG_TAMIL
            lower in listOf("kn", "kn-in", "kannada") -> TAG_KANNADA
            lower in listOf("ml", "ml-in", "malayalam") -> TAG_MALAYALAM
            lower in listOf("bn", "bn-in", "bengali") -> TAG_BENGALI
            lower in listOf("mr", "mr-in", "marathi") -> TAG_MARATHI
            lower in listOf("gu", "gu-in", "gujarati") -> TAG_GUJARATI
            lower in listOf("pa", "pa-in", "punjabi") -> TAG_PUNJABI
            lower in listOf("ur", "ur-in", "urdu") -> TAG_URDU
            lower.contains("-") -> input.trim()
            else -> null
        }
    }

    private fun resolveDeviceLocaleTag(): String {
        val def = Locale.getDefault()
        val lang = def.language
        return when (lang) {
            "te" -> TAG_TELUGU
            "hi" -> TAG_HINDI
            "ta" -> TAG_TAMIL
            "kn" -> TAG_KANNADA
            "ml" -> TAG_MALAYALAM
            "bn" -> TAG_BENGALI
            "mr" -> TAG_MARATHI
            "gu" -> TAG_GUJARATI
            "pa" -> TAG_PUNJABI
            "ur" -> TAG_URDU
            else -> TAG_ENGLISH_IN
        }
    }
}
