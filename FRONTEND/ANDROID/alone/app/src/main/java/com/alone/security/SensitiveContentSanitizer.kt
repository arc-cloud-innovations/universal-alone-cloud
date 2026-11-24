package com.alone.security

/**
 * Sanitizes screen content, user text, and agent observations to prevent
 * accidental leakage or logging of sensitive data (OTP, PIN, CVV, Cards, Passwords).
 */
object SensitiveContentSanitizer {

    private val CARD_REGEX = Regex("\\b(?:\\d[ -]*?){13,19}\\b")
    private val CVV_REGEX = Regex("(?i)\\b(?:cvv|cvc|security code)(?:\\s+(?:is|was|code))?\\s*[:=]?\\s*\\d{3,4}\\b")
    private val OTP_REGEX = Regex("(?i)\\b(?:otp|one time password|verification code|pin|code)(?:\\s+(?:is|was|code))?\\s*[:=]?\\s*\\d{4,8}\\b")
    private val PASSWORD_REGEX = Regex("(?i)\\b(?:password|passwd|pwd)\\s*[:=]?\\s*[^\\s]{4,32}\\b")
    private val BEARER_REGEX = Regex("(?i)\\b(?:bearer|token|apikey|secret|key)\\s*[:=]?\\s*[a-zA-Z0-9_\\-.]{16,}\\b")

    /**
     * Replaces detected sensitive credentials and identifiers with [REDACTED].
     */
    fun sanitize(input: String?): String {
        if (input.isNullOrBlank()) return ""

        var result = input
        result = CVV_REGEX.replace(result, "[REDACTED_CVV]")
        result = OTP_REGEX.replace(result, "[REDACTED_OTP]")
        result = PASSWORD_REGEX.replace(result, "[REDACTED_PASSWORD]")
        result = BEARER_REGEX.replace(result, "[REDACTED_CREDENTIAL]")
        result = CARD_REGEX.replace(result) { match ->
            val digits = match.value.filter { it.isDigit() }
            if (digits.length in 13..19) "[REDACTED_CARD]" else match.value
        }
        return result
    }

    /**
     * Checks if the text contains high-risk confidential patterns.
     */
    fun containsSensitiveData(input: String?): Boolean {
        if (input.isNullOrBlank()) return false
        return CVV_REGEX.containsMatchIn(input) ||
                OTP_REGEX.containsMatchIn(input) ||
                PASSWORD_REGEX.containsMatchIn(input) ||
                BEARER_REGEX.containsMatchIn(input) ||
                CARD_REGEX.containsMatchIn(input)
    }
}
