package com.alone.naturallanguage

/**
 * Manages tone, conciseness, and human-like natural phrasing for ALONE voice responses.
 * Ensures the assistant speaks naturally without robotic patterns or internal variable leaks.
 */
object ResponseStyleManager {

    fun formatSuccess(action: String, target: String?): String {
        return when (action) {
            "open_app" -> {
                val app = target ?: "the application"
                "Sure, $app is open."
            }
            "close_app" -> "Closed $target."
            "toggle_wifi" -> "Wi-Fi is updated."
            "toggle_flashlight" -> "Flashlight updated."
            "media_play" -> "Playing now."
            "media_pause" -> "Paused."
            else -> "Done."
        }
    }

    fun formatFailure(action: String, reason: String?): String {
        val cleanReason = reason?.lowercase() ?: ""
        return when {
            cleanReason.contains("not installed") || cleanReason.contains("not available") ->
                "I couldn't complete that because the application isn't available on this device."
            cleanReason.contains("permission") ->
                "I couldn't do that because the required Android permission is missing."
            cleanReason.contains("timeout") ->
                "The action took too long to complete. Please try again."
            else -> "I couldn't complete that action right now."
        }
    }

    fun sanitizeForSpeech(rawText: String): String {
        return rawText
            .replace(Regex("ACTION_COMPLETED=[^\\s]+"), "")
            .replace(Regex("TOOL=[^\\s]+"), "")
            .replace(Regex("STATUS=[^\\s]+"), "")
            .replace(Regex("\\{[^}]*\\}"), "") // Strip raw JSON
            .trim()
            .ifBlank { "Done." }
    }
}
