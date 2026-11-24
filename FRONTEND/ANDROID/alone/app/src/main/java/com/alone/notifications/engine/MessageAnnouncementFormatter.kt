package com.alone.notifications.engine

import com.alone.notifications.model.AloneMessageEvent
import com.alone.speech.ResponseLanguageDetector

/**
 * Formats structured notification and message events into conversational,
 * speech-friendly announcements spoken by the ALONE assistant.
 *
 * Multilingual & Pronunciation Rules:
 * - Detects Telugu (and Indic) notification text and formats natural spoken Telugu phrasing.
 * - Preserves Unicode combining marks (\p{M}: vowel signs, viramas, matras, anusvaras).
 * - Strips URLs, digits, emojis, and unpronounceable punctuation while retaining
 *   natural words, names, and punctuation for realistic TTS pacing.
 */
object MessageAnnouncementFormatter {

    /**
     * Sanitizes a sender name or title to clean, pronounceable text.
     * Strips URLs, digits, emojis, and symbols so phone numbers and noise are never read out.
     * Preserves letters and combining marks (\p{L}\p{M}) for all languages including Telugu.
     */
    fun cleanNameText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw
        // Remove URLs
        text = text.replace(Regex("""https?://\S+"""), "")
        // Keep letters, combining marks (vowel signs/matras/virama/anusvara), whitespace, hyphens, and apostrophes
        text = text.replace(Regex("""[^\p{L}\p{M}\s'-]"""), " ")
        // Normalize whitespace
        text = text.replace(Regex("""\s+"""), " ").trim()

        val letterCount = text.count { it.isLetter() || ResponseLanguageDetector.isTeluguChar(it) }
        return if (letterCount >= 1) text else ""
    }

    /**
     * Sanitizes message preview content to remove URLs, digits, and unpronounceable symbols
     * while preserving letters, combining marks (\p{M}: vowel signs/matras/virama/anusvara),
     * and natural sentence punctuation for TTS cadence.
     */
    fun cleanContentText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw
        // Remove URLs
        text = text.replace(Regex("""https?://\S+"""), "")
        // Remove digits, emojis, and abnormal symbols, keeping natural letters, combining marks, and punctuation
        text = text.replace(Regex("""[^\p{L}\p{M}\s.,!?'-]"""), " ")
        text = text.replace(Regex("""\s+"""), " ").trim()
        return text
    }

    /**
     * Formats announcement for a single message/notification event.
     * Informs the notification source and content clearly to the user in their language.
     */
    fun formatSingleMessage(
        event: AloneMessageEvent,
        speakSenderName: Boolean = true,
        speakContent: Boolean = true,
        isDeviceLocked: Boolean = false,
        lockScreenBehavior: String = "SENDER_ONLY"
    ): String {
        // Enforce lock-screen privacy constraints
        val effectiveSpeakContent = if (isDeviceLocked) {
            lockScreenBehavior == "FULL_CONTENT" && speakContent
        } else {
            speakContent
        }

        val effectiveSpeakSender = if (isDeviceLocked) {
            lockScreenBehavior in listOf("SENDER_ONLY", "FULL_CONTENT") && speakSenderName
        } else {
            speakSenderName
        }

        // Clean sender name
        val rawSender = event.senderName?.takeIf { it.isNotBlank() }
            ?: event.title?.takeIf { it.isNotBlank() }
        val cleanSender = cleanNameText(rawSender)

        // Clean app name
        val app = cleanNameText(event.applicationName).ifBlank { "Notification" }

        // Clean message content
        val cleanContent = if (effectiveSpeakContent) {
            cleanContentText(event.messagePreview?.take(180))
        } else ""

        val hasValidSender = effectiveSpeakSender && cleanSender.isNotBlank() &&
                !cleanSender.equals("Someone", ignoreCase = true) &&
                !cleanSender.equals("Unknown", ignoreCase = true) &&
                !cleanSender.equals(app, ignoreCase = true)

        val isMessage = event.isConversation ||
                event.packageName.contains("message", ignoreCase = true) ||
                event.packageName.contains("whatsapp", ignoreCase = true) ||
                event.packageName.contains("telegram", ignoreCase = true) ||
                event.packageName.contains("signal", ignoreCase = true) ||
                event.packageName.contains("sms", ignoreCase = true) ||
                event.packageName.contains("mms", ignoreCase = true) ||
                event.applicationName?.contains("message", ignoreCase = true) == true ||
                event.applicationName?.contains("whatsapp", ignoreCase = true) == true ||
                event.applicationName?.contains("telegram", ignoreCase = true) == true ||
                event.applicationName?.contains("signal", ignoreCase = true) == true

        val isDefaultMessagesApp = app.equals("Messages", ignoreCase = true) ||
                app.equals("Messaging", ignoreCase = true) ||
                app.equals("SMS", ignoreCase = true)

        // Check if message content or sender is in Telugu
        val isTelugu = (cleanContent.isNotBlank() && cleanContent.any { ResponseLanguageDetector.isTeluguChar(it) }) ||
                (hasValidSender && cleanSender.any { ResponseLanguageDetector.isTeluguChar(it) })

        if (isTelugu) {
            val itemType = if (isMessage) "మెసేజ్" else "నోటిఫికేషన్"
            return when {
                effectiveSpeakContent && cleanContent.isNotBlank() && hasValidSender -> {
                    if (!app.equals("Notification", ignoreCase = true) && !isDefaultMessagesApp && !cleanSender.contains(app, ignoreCase = true)) {
                        "సర్, మీకు $app లో $cleanSender నుండి కొత్త $itemType వచ్చింది: $cleanContent"
                    } else {
                        "సర్, మీకు $cleanSender నుండి కొత్త $itemType వచ్చింది: $cleanContent"
                    }
                }
                effectiveSpeakContent && cleanContent.isNotBlank() -> {
                    if (!app.equals("Notification", ignoreCase = true)) {
                        "సర్, మీకు $app నుండి కొత్త $itemType వచ్చింది: $cleanContent"
                    } else {
                        "సర్, మీకు కొత్త $itemType వచ్చింది: $cleanContent"
                    }
                }
                hasValidSender -> {
                    if (!app.equals("Notification", ignoreCase = true) && !isDefaultMessagesApp && !cleanSender.contains(app, ignoreCase = true)) {
                        "సర్, మీకు $app లో $cleanSender నుండి కొత్త $itemType వచ్చింది."
                    } else {
                        "సర్, మీకు $cleanSender నుండి కొత్త $itemType వచ్చింది."
                    }
                }
                app.isNotBlank() && !app.equals("Notification", ignoreCase = true) -> {
                    "సర్, మీకు $app నుండి కొత్త $itemType వచ్చింది."
                }
                else -> {
                    "సర్, మీకు కొత్త నోటిఫికేషన్ వచ్చింది."
                }
            }
        }

        // Standard English announcement
        val itemType = if (isMessage) "message" else "notification"
        return when {
            // Case 1: Has content and valid sender
            effectiveSpeakContent && cleanContent.isNotBlank() && hasValidSender -> {
                if (!app.equals("Notification", ignoreCase = true) && !isDefaultMessagesApp && !cleanSender.contains(app, ignoreCase = true)) {
                    "Sir, you have a new $itemType from $cleanSender on $app: $cleanContent"
                } else {
                    "Sir, you have a new $itemType from $cleanSender: $cleanContent"
                }
            }

            // Case 2: Has content, from app
            effectiveSpeakContent && cleanContent.isNotBlank() -> {
                "Sir, you have a new $itemType from $app: $cleanContent"
            }

            // Case 3: Sender only
            hasValidSender -> {
                if (!app.equals("Notification", ignoreCase = true) && !isDefaultMessagesApp && !cleanSender.contains(app, ignoreCase = true)) {
                    "Sir, you have a new $itemType from $cleanSender on $app."
                } else {
                    "Sir, you have a new $itemType from $cleanSender."
                }
            }

            // Case 4: App name only
            app.isNotBlank() && !app.equals("Notification", ignoreCase = true) -> {
                if (isMessage) {
                    "Sir, you have a new message on $app."
                } else {
                    "Sir, you have a new notification from $app."
                }
            }

            // Case 5: Generic fallback
            else -> {
                "Sir, you have a new notification."
            }
        }
    }

    /**
     * Formats an aggregated announcement when multiple messages arrive in quick succession.
     */
    fun formatMultipleMessages(
        events: List<AloneMessageEvent>,
        speakSenderName: Boolean = true
    ): String {
        if (events.isEmpty()) return "Sir, you have a new notification."
        if (events.size == 1) return formatSingleMessage(events[0], speakSenderName, speakContent = true)

        val allConversations = events.all {
            it.isConversation ||
            it.packageName.contains("message", ignoreCase = true) ||
            it.packageName.contains("whatsapp", ignoreCase = true) ||
            it.packageName.contains("telegram", ignoreCase = true) ||
            it.packageName.contains("signal", ignoreCase = true) ||
            it.packageName.contains("sms", ignoreCase = true) ||
            it.packageName.contains("mms", ignoreCase = true) ||
            it.applicationName?.contains("message", ignoreCase = true) == true ||
            it.applicationName?.contains("whatsapp", ignoreCase = true) == true ||
            it.applicationName?.contains("telegram", ignoreCase = true) == true ||
            it.applicationName?.contains("signal", ignoreCase = true) == true
        }

        val uniqueSenders = events
            .map { cleanNameText(it.senderName ?: it.title) }
            .filter { it.isNotBlank() && !it.equals("Someone", ignoreCase = true) }
            .distinct()

        val app = events.firstOrNull()?.let { cleanNameText(it.applicationName) }?.ifBlank { "Messages" } ?: "Messages"

        val isTelugu = events.any { ev ->
            ev.messagePreview?.any { ResponseLanguageDetector.isTeluguChar(it) } == true ||
            ev.senderName?.any { ResponseLanguageDetector.isTeluguChar(it) } == true ||
            ev.title?.any { ResponseLanguageDetector.isTeluguChar(it) } == true
        }

        if (isTelugu) {
            val itemType = if (allConversations) "మెసేజ్‌లు" else "నోటిఫికేషన్‌లు"
            return when {
                uniqueSenders.size == 1 && speakSenderName -> {
                    "సర్, మీకు $app లో ${uniqueSenders[0]} నుండి కొత్త $itemType వచ్చాయి."
                }
                uniqueSenders.size == 2 && speakSenderName -> {
                    "సర్, మీకు $app లో ${uniqueSenders[0]} మరియు ${uniqueSenders[1]} నుండి కొత్త $itemType వచ్చాయి."
                }
                else -> {
                    "సర్, మీకు $app లో కొత్త $itemType వచ్చాయి."
                }
            }
        }

        val itemType = if (allConversations) "messages" else "notifications"

        return when {
            uniqueSenders.size == 1 && speakSenderName -> {
                "Sir, you have new messages from ${uniqueSenders[0]} on $app."
            }

            uniqueSenders.size == 2 && speakSenderName -> {
                "Sir, you have new messages from ${uniqueSenders[0]} and ${uniqueSenders[1]} on $app."
            }

            else -> {
                "Sir, you have new $itemType on $app."
            }
        }
    }
}
