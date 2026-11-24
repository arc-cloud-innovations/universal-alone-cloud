package com.alone.calling

/**
 * Normalizes and resolves phone numbers for outgoing calls.
 */
object PhoneNumberResolver {

    /**
     * Cleans a phone number string by removing formatting characters,
     * while preserving leading '+' for international numbers.
     */
    fun cleanPhoneNumber(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        return if (hasPlus) "+$digits" else digits
    }

    /**
     * Checks if a phone number appears valid for placing a call.
     */
    fun isValidPhoneNumber(number: String?): Boolean {
        val cleaned = cleanPhoneNumber(number)
        return cleaned.length in 3..16
    }

    /**
     * Resolves numbers from a list.
     * Deduplicates identical normalized numbers.
     */
    fun resolveUniqueNumbers(rawNumbers: List<String>): List<String> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()
        for (raw in rawNumbers) {
            val cleaned = cleanPhoneNumber(raw)
            if (isValidPhoneNumber(cleaned) && seen.add(cleaned)) {
                result.add(raw.trim())
            }
        }
        return result
    }
}
