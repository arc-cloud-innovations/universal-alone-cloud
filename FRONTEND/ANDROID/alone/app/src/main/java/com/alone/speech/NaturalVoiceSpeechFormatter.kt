package com.alone.speech

import java.util.Locale

/**
 * Natural Voice Speech Formatter for ALONE AI Assistant & Chatbot.
 *
 * Solves the truncation bug where speech halts at periods in person initials
 * (e.g. "A. P. J. Abdul Kalam" stopping after "A.") or abbreviations ("Dr.", "Mr.", "U.S.").
 * Also eliminates citation brackets like [4][5] and markdown headers from spoken voice.
 */
object NaturalVoiceSpeechFormatter {

    private val ABBREVIATIONS_REGEX = Regex(
        "(?i)\\b(Dr|Mr|Mrs|Ms|Prof|Gov|Gen|Pres|Sen|Rep|Rev|Hon|St|Capt|Lt|Col|Maj|Sgt|Sr|Jr|vs|etc|e\\.g|i\\.e|U\\.S|U\\.K|U\\.N|approx|dept|univ|vol|no|fig|inc|corp|ltd|co)\\."
    )

    private val SINGLE_INITIAL_REGEX = Regex("(?<=\\b[A-Za-z])\\.")
    private val DECIMAL_NUMBER_REGEX = Regex("(\\d+)\\.(\\d+)")
    private val CITATION_REGEX = Regex("\\[\\d+\\]")
    private val MARKDOWN_IMAGE_REGEX = Regex("!\\[[^\\]]*\\]\\([^)]+\\)")
    private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)\\]\\([^)]+\\)")

    /**
     * Extracts a clean, fluent, multi-sentence spoken explanation from markdown or synthesized text.
     * Guarantees initials and abbreviations do NOT trigger premature speech cutoff.
     */
    fun extractSpeechSummary(rawText: String, maxChars: Int = 800): String {
        if (rawText.isBlank()) return ""

        // 1. Remove markdown images, citations ([1], [4][5]), sources footer, and links
        var text = rawText
            .replace(MARKDOWN_IMAGE_REGEX, "")
            .replace(CITATION_REGEX, "")
            .replace(Regex("(?i)\n*Sources?:.*", RegexOption.DOT_MATCHES_ALL), "")
            .replace(MARKDOWN_LINK_REGEX, "$1")
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("\\*([^*]+)\\*"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("^###?[^\n]*\n*"), "")
            .replace(Regex("(?i)^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\s*"), "")

        // 2. Separate into lines and skip pure standalone title lines
        val rawLines = text.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        if (rawLines.isEmpty()) return ""

        // If the first line is short and doesn't end with sentence terminator, it's a heading/name
        val bodyText = if (rawLines.size > 1 && rawLines[0].length < 50 && !rawLines[0].endsWith(".") && !rawLines[0].endsWith("!")) {
            rawLines.drop(1).joinToString(" ")
        } else {
            rawLines.joinToString(" ")
        }

        // 3. Protect initials, abbreviations, and decimals from splitting
        var protected = SINGLE_INITIAL_REGEX.replace(bodyText, "§DOT§")
        protected = ABBREVIATIONS_REGEX.replace(protected, "$1§DOT§")
        protected = DECIMAL_NUMBER_REGEX.replace(protected, "$1§DOT§$2")

        // 4. Split on true sentence boundaries (lookbehind for . ! ? followed by space and capital or end)
        val rawSentences = protected.split(Regex("(?<=[.!?।])\\s+"))
            .map { it.replace("§DOT§", ".").trim() }
            .filter { it.isNotBlank() }

        if (rawSentences.isEmpty()) {
            return cleanForSpeech(bodyText.take(maxChars).trim())
        }

        // 5. Accumulate sentences to form a complete, comprehensive natural voice explanation
        val selected = StringBuilder()
        for (sentence in rawSentences) {
            val cleanSentence = cleanForSpeech(sentence)
            if (cleanSentence.isBlank()) continue

            if (selected.isNotEmpty() && (selected.length + cleanSentence.length + 1) > maxChars) {
                break
            }

            if (selected.isNotEmpty()) selected.append(" ")
            selected.append(cleanSentence)

            if (selected.length >= maxChars) break
        }

        val result = selected.toString().trim()
        if (result.length > maxChars) {
            // Trim to the last complete sentence within limit
            val lastPeriod = result.take(maxChars).lastIndexOfAny(charArrayOf('.', '!', '?', '।'))
            return if (lastPeriod > 50) {
                result.substring(0, lastPeriod + 1).trim()
            } else {
                result.take(maxChars).trim()
            }
        }

        return result
    }

    /**
     * Sanitizes any text string for Text-To-Speech output.
     */
    fun cleanForSpeech(text: String): String {
        return text
            .replace(CITATION_REGEX, "")
            .replace(Regex("[*#_~`|\\[\\]()]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
