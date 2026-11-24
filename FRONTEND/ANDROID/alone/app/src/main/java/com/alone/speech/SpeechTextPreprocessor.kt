package com.alone.speech

import java.util.regex.Pattern

/**
 * Normalizes and prepares assistant responses for high-fidelity multilingual TTS.
 *
 * Preserves all Indian Unicode scripts, vowel signs, matras, viramas, and diacritics.
 * Never applies ASCII-only stripping or destructive Romanization.
 */
object SpeechTextPreprocessor {

    private val URL_PATTERN = Pattern.compile("https?://(www\\.)?([a-zA-Z0-9.-]+)(/[^\\s]*)?", Pattern.CASE_INSENSITIVE)
    private val PERCENT_PATTERN = Pattern.compile("(\\b\\d+)\\s*%")
    private val RUPEE_SYMBOL_PATTERN = Pattern.compile("₹\\s*(\\d+)")
    private val DOLLAR_SYMBOL_PATTERN = Pattern.compile("\\$\\s*(\\d+)")
    private val RUPEE_TEXT_PATTERN = Pattern.compile("(?i)\\b(?:Rs\\.?|INR)\\s*(\\d+)")
    private val MULTI_SPACE_PATTERN = Pattern.compile("[ \\t]{2,}")
    private val MULTI_PUNCT_PATTERN = Pattern.compile("([.!?]){2,}")
    private val MARKDOWN_BOLD_ASTERISK = Pattern.compile("\\*{1,3}([^*]+)\\*{1,3}")
    private val MARKDOWN_BOLD_UNDERSCORE = Pattern.compile("(?<=\\s|^)_{1,3}([^_]+)_{1,3}(?=\\s|$)")
    private val MARKDOWN_CODE_BLOCK = Pattern.compile("```[a-zA-Z]*\\s*([\\s\\S]*?)```")
    private val MARKDOWN_INLINE_CODE = Pattern.compile("`([^`]+)`")
    private val MARKDOWN_BULLETS = Pattern.compile("(?m)^\\s*[-*•]\\s+")

    /**
     * Configurable pronunciation overrides dictionary for spoken output.
     * Prevents engines from spelling out abbreviations or mispronouncing names.
     */
    private val pronunciationOverrides = mutableMapOf(
        "ALONE" to "Alone",
        "STONE" to "Stone",
        "API" to "A P I",
        "APIs" to "A P Is",
        "CEO" to "C E O",
        "AI" to "A I",
        "UI" to "U I",
        "URL" to "U R L",
        "URLs" to "U R Ls",
        "SDK" to "S D K",
        "TTS" to "T T S",
        "FCM" to "F C M"
    )

    fun registerPronunciationOverride(term: String, spokenForm: String) {
        pronunciationOverrides[term] = spokenForm
    }

    fun removePronunciationOverride(term: String) {
        pronunciationOverrides.remove(term)
    }

    /**
     * Preprocesses raw response text into natural, clean speech text.
     */
    fun preprocess(rawText: String): String {
        if (rawText.isBlank()) return ""

        var text = rawText

        // 1. Strip markdown code blocks & inline code
        text = MARKDOWN_CODE_BLOCK.matcher(text).replaceAll(" $1 ")
        text = MARKDOWN_INLINE_CODE.matcher(text).replaceAll(" $1 ")

        // 2. Strip markdown headers and bullets
        text = MARKDOWN_BULLETS.matcher(text).replaceAll("")
        text = text.replace(Regex("(?m)^#+\\s*"), "")

        // 3. Strip bold/italic formatting symbols
        text = MARKDOWN_BOLD_ASTERISK.matcher(text).replaceAll("$1")
        text = MARKDOWN_BOLD_UNDERSCORE.matcher(text).replaceAll("$1")

        // 4. Normalize URLs to readable names
        text = URL_PATTERN.toRegex().replace(text) { mr ->
            val host = mr.groupValues.getOrNull(2) ?: "website"
            val simpleHost = host.split(".").dropLast(1).lastOrNull() ?: host
            " $simpleHost link "
        }

        // 5. Normalize Percentages: "25%" -> "25 percent"
        text = PERCENT_PATTERN.matcher(text).replaceAll("$1 percent")

        // 6. Normalize Currencies
        text = RUPEE_SYMBOL_PATTERN.matcher(text).replaceAll("$1 rupees")
        text = DOLLAR_SYMBOL_PATTERN.matcher(text).replaceAll("$1 dollars")
        text = RUPEE_TEXT_PATTERN.matcher(text).replaceAll("$1 rupees")

        // 7. Apply pronunciation overrides (using whole-word boundaries)
        for ((term, spoken) in pronunciationOverrides) {
            val pattern = Regex("\\b${Regex.escape(term)}\\b")
            text = pattern.replace(text, spoken)
        }

        // 8. Clean up repeated punctuation while preserving single punctuation marks and newlines
        text = MULTI_PUNCT_PATTERN.matcher(text).replaceAll("$1")
        text = MULTI_SPACE_PATTERN.matcher(text).replaceAll(" ")

        return text.trim()
    }
}
