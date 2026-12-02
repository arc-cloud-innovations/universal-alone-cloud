package com.alone.voice

/**
 * High-fidelity phonetic transliterator converting Telugu Unicode script (U+0C00 - U+0C7F)
 * into Romanized Telugu (Telish) phonetically optimized for Indian English (en-IN) TTS engines.
 *
 * Provides a seamless speech fallback when native Telugu TTS voice packs are not pre-installed
 * on the user's Android device, ensuring the assistant always speaks aloud rather than falling silent.
 */
object TeluguTransliterator {

    private val VOWELS = mapOf(
        '\u0C05' to "a",   // అ
        '\u0C06' to "aa",  // ఆ
        '\u0C07' to "i",   // ఇ
        '\u0C08' to "ee",  // ఈ
        '\u0C09' to "u",   // ఉ
        '\u0C0A' to "oo",  // ఊ
        '\u0C0B' to "ru",  // ఋ
        '\u0C60' to "roo", // ౠ
        '\u0C0E' to "e",   // ఎ
        '\u0C0F' to "e",   // ఏ
        '\u0C10' to "ai",  // ఐ
        '\u0C12' to "o",   // ఒ
        '\u0C13' to "o",   // ఓ
        '\u0C14' to "au"   // ఔ
    )

    private val CONSONANTS = mapOf(
        '\u0C15' to "k",   // క
        '\u0C16' to "kh",  // ఖ
        '\u0C17' to "g",   // గ
        '\u0C18' to "gh",  // ఘ
        '\u0C19' to "ng",  // ఙ
        '\u0C1A' to "ch",  // చ
        '\u0C1B' to "chh", // ఛ
        '\u0C1C' to "j",   // జ
        '\u0C1D' to "jh",  // ఝ
        '\u0C1E' to "ny",  // ఞ
        '\u0C1F' to "t",   // ట
        '\u0C20' to "th",  // ఠ
        '\u0C21' to "d",   // డ
        '\u0C22' to "dh",  // ఢ
        '\u0C23' to "n",   // ణ
        '\u0C24' to "th",  // త
        '\u0C25' to "th",  // థ
        '\u0C26' to "d",   // ద
        '\u0C27' to "dh",  // ధ
        '\u0C28' to "n",   // న
        '\u0C2A' to "p",   // ప
        '\u0C2B' to "ph",  // ఫ
        '\u0C2C' to "b",   // బ
        '\u0C2D' to "bh",  // భ
        '\u0C2E' to "m",   // మ
        '\u0C2F' to "y",   // య
        '\u0C30' to "r",   // ర
        '\u0C31' to "r",   // ఱ
        '\u0C32' to "l",   // ల
        '\u0C33' to "l",   // ళ
        '\u0C35' to "v",   // వ
        '\u0C36' to "sh",  // శ
        '\u0C37' to "sh",  // ష
        '\u0C38' to "s",   // స
        '\u0C39' to "h"    // హ
    )

    private val MATRAS = mapOf(
        '\u0C3E' to "aa",  // ా
        '\u0C3F' to "i",   // ి
        '\u0C40' to "ee",  // ీ
        '\u0C41' to "u",   // ు
        '\u0C42' to "oo",  // ూ
        '\u0C43' to "ru",  // ృ
        '\u0C44' to "roo", // ౄ
        '\u0C46' to "e",   // ె
        '\u0C47' to "e",   // ే
        '\u0C48' to "ai",  // ై
        '\u0C4A' to "o",   // ొ
        '\u0C4B' to "o",   // ో
        '\u0C4C' to "au",  // ౌ
        '\u0C55' to "",    // ౕ (length mark)
        '\u0C56' to "i"    // ౖ (ai length mark)
    )

    private const val VIRAMA = '\u0C4D'   // ్ (halant)
    private const val ANUSVARA = '\u0C02' // ం
    private const val VISARGA = '\u0C03'  // ః

    // Labial consonants: Anusvara before labials represents 'm'
    private val LABIALS = setOf('\u0C2A', '\u0C2B', '\u0C2C', '\u0C2D', '\u0C2E')

    private val DIGITS = mapOf(
        '\u0C66' to "0", '\u0C67' to "1", '\u0C68' to "2", '\u0C69' to "3", '\u0C6A' to "4",
        '\u0C6B' to "5", '\u0C6C' to "6", '\u0C6D' to "7", '\u0C6E' to "8", '\u0C6F' to "9"
    )

    /**
     * Checks whether the given text contains any Telugu Unicode characters.
     */
    fun hasTeluguChars(text: String): Boolean {
        for (c in text) {
            if (c in '\u0C00'..'\u0C7F') return true
        }
        return false
    }

    /**
     * Transliterates Telugu script into natural phonetic Latin text (Telish).
     * Any Latin, punctuation, or whitespace characters in the text are preserved unchanged.
     */
    fun transliterate(text: String): String {
        if (text.isBlank()) return text
        if (!hasTeluguChars(text)) return text

        val out = StringBuilder()
        val n = text.length
        var i = 0

        while (i < n) {
            val c = text[i]

            when {
                DIGITS.containsKey(c) -> {
                    out.append(DIGITS[c])
                    i++
                }
                VOWELS.containsKey(c) -> {
                    out.append(VOWELS[c])
                    i++
                }
                CONSONANTS.containsKey(c) -> {
                    val base = CONSONANTS[c] ?: ""
                    if (i + 1 < n) {
                        val nxt = text[i + 1]
                        if (nxt == VIRAMA) {
                            // Suppress inherent 'a'
                            out.append(base)
                            i += 2
                        } else if (MATRAS.containsKey(nxt)) {
                            // Apply matra vowel
                            out.append(base).append(MATRAS[nxt])
                            i += 2
                        } else {
                            // Inherent 'a'
                            out.append(base).append("a")
                            i++
                        }
                    } else {
                        out.append(base).append("a")
                        i++
                    }
                }
                MATRAS.containsKey(c) -> {
                    out.append(MATRAS[c])
                    i++
                }
                c == ANUSVARA -> {
                    val nextChar = if (i + 1 < n) text[i + 1] else null
                    if (nextChar == null || nextChar.isWhitespace() || nextChar in ".,!?:;\"'") {
                        out.append("m")
                    } else if (LABIALS.contains(nextChar)) {
                        out.append("m")
                    } else {
                        out.append("n")
                    }
                    i++
                }
                c == VISARGA -> {
                    out.append("h")
                    i++
                }
                c == VIRAMA -> {
                    i++
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }

        var result = out.toString()
        // Phonetic smoothing for natural Indian English TTS pronunciation
        result = result
            .replace("chch", "cch")
            .replace("thth", "tth")
            .replace("shsh", "ssh")
            .replace("khkh", "kkh")
            .replace("phph", "pph")
            .replace("bhbh", "bbh")
            .replace(Regex("""\s+"""), " ")
            .trim()

        return result
    }
}
