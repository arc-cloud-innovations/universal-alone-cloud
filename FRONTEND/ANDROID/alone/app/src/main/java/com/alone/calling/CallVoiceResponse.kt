package com.alone.calling

/**
 * State-aware voice and text responses for call events.
 * Strictly adheres to verified states — never assumes connection before Android ACTIVE.
 */
object CallVoiceResponse {

    fun forInitiated(contactName: String?): String {
        val target = contactName?.takeIf { it.isNotBlank() } ?: "contact"
        return "Calling $target."
    }

    fun forRinging(contactName: String?): String {
        val target = contactName?.takeIf { it.isNotBlank() } ?: "the contact"
        return "$target's phone is ringing."
    }

    fun forConnecting(): String {
        return "Connecting..."
    }

    fun forConnected(): String {
        return "Call connected."
    }

    fun forDisconnected(contactName: String?, reason: String?): String {
        val target = contactName?.takeIf { it.isNotBlank() } ?: "contact"
        return when (reason?.lowercase()) {
            "rejected", "declined" -> "The call was rejected."
            "no_answer", "missed", "timeout" -> "$target didn't answer."
            "busy" -> "The line is busy."
            else -> "The call has ended."
        }
    }

    fun forFailure(reason: String? = null): String {
        return when (reason?.lowercase()) {
            "permission_denied" -> "I don't have permission to make phone calls."
            "contacts_permission_denied" -> "I don't have permission to access your contacts."
            "not_found" -> "I couldn't find that contact."
            "no_phone_number" -> "I couldn't find a phone number for that contact."
            "telecom_unavailable" -> "Phone calling is currently unavailable on this device."
            else -> "I couldn't start the call."
        }
    }

    fun forMultipleContacts(contactName: String): String {
        return "I found multiple contacts named $contactName. Which one do you mean?"
    }

    fun forMultiplePhoneNumbers(): String {
        return "Which number should I call?"
    }

    fun forContactNotFound(): String {
        return "I couldn't find that contact."
    }
}
