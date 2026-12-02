package com.alone.voice

import java.util.regex.Pattern

/**
 * Normalizes assistant responses for natural, speech-friendly Text-to-Speech synthesis.
 * Handles numbers, currency, URLs, markdown, and excessive punctuation without altering semantics.
 */
object SpeechTextNormalizer {

    private val URL_PATTERN = Pattern.compile("https?://(www\\.)?([a-zA-Z0-9.-]+)(/[^\\s]*)?", Pattern.CASE_INSENSITIVE)
    private val PERCENT_PATTERN = Pattern.compile("(\\b\\d+)\\s*%")
    private val RUPEE_SYMBOL_PATTERN = Pattern.compile("₹\\s*(\\d+)")
    private val RUPEE_TEXT_PATTERN = Pattern.compile("(?i)\\b(?:Rs\\.?|INR)\\s*(\\d+)")
    private val TIME_PATTERN = Pattern.compile("(?i)\\b(\\d{1,2}):(\\d{2})\\b")
    private val MULTI_SPACE_PATTERN = Pattern.compile("\\s{2,}")
    private val MULTI_PUNCT_PATTERN = Pattern.compile("([.!?]){2,}")
    private val MARKDOWN_BOLD_ASTERISK = Pattern.compile("\\*{1,3}([^*]+)\\*{1,3}")
    private val MARKDOWN_BOLD_UNDERSCORE = Pattern.compile("(?<=\\s|^)_{1,3}([^_]+)_{1,3}(?=\\s|$)")
    private val MARKDOWN_CODE_BLOCK = Pattern.compile("```[a-zA-Z]*\\s*([\\s\\S]*?)```")
    private val MARKDOWN_INLINE_CODE = Pattern.compile("`([^`]+)`")
    private val MARKDOWN_BULLETS = Pattern.compile("(?m)^\\s*[-*•]\\s+")

    fun normalize(rawText: String): String {
        if (rawText.isBlank()) return ""

        var text = rawText

        // 1. Strip markdown code blocks
        text = MARKDOWN_CODE_BLOCK.matcher(text).replaceAll(" $1 ")
        text = MARKDOWN_INLINE_CODE.matcher(text).replaceAll(" $1 ")

        // 2. Strip markdown headers and bullets
        text = MARKDOWN_BULLETS.matcher(text).replaceAll("")
        text = text.replace(Regex("(?m)^#+\\s*"), "")

        // 3. Strip bold/italic formatting symbols (handling * and _ separately to preserve snake_case)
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

        // 6. Normalize Currencies: "₹500" -> "500 rupees"
        text = RUPEE_SYMBOL_PATTERN.matcher(text).replaceAll("$1 rupees")
        text = RUPEE_TEXT_PATTERN.matcher(text).replaceAll("$1 rupees")

        // 7. Normalize Time (e.g. 12:30 -> 12 30 for natural cadence)
        text = TIME_PATTERN.toRegex().replace(text) { mr ->
            val hours = mr.groupValues.getOrNull(1) ?: ""
            val mins = mr.groupValues.getOrNull(2) ?: ""
            if (mins == "00") "$hours o'clock" else "$hours $mins"
        }

        // 8. Clean up repeated punctuation and extra spaces
        text = MULTI_PUNCT_PATTERN.matcher(text).replaceAll("$1")
        text = MULTI_SPACE_PATTERN.matcher(text).replaceAll(" ")

        return text.trim()
    }
}
