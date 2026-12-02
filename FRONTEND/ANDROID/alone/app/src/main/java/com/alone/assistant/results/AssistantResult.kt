package com.alone.assistant.results

/**
 * Categorical type of result returned by ALONE Assistant.
 * Used by ResultCardRenderer to determine the appropriate visual representation.
 */
enum class ResultType {
    PERSON,
    LOCATION,
    FILE,
    EMAIL_OR_MESSAGE,
    CALENDAR,
    SEARCH_LIST,
    WEBPAGE_OR_SUMMARY,
    ACTION_CONFIRMATION,
    CONVERSATIONAL,
    ERROR
}

/**
 * An individual item within a structured result (e.g. one file, one contact, one calendar entry, one search hit).
 */
data class ResultItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val details: String? = null,
    val iconType: String = "GENERIC", // "FILE_PPT", "FILE_DOC", "FILE_PDF", "CONTACT", "CALENDAR", "LOCATION", "WEB", "MESSAGE"
    val timestamp: Long? = null,
    val actionPayload: String? = null,
    val uri: String? = null,
    val metadata: Map<String, Any> = emptyMap()
)

/**
 * An action button on a result card (e.g., "Open", "Call", "Open in Maps", "Confirm", "Cancel").
 */
data class ResultAction(
    val id: String,
    val label: String,
    val actionType: String, // "OPEN_URI", "DIAL", "MAPS", "CONFIRM_ACTION", "CANCEL_ACTION", "CUSTOM"
    val payload: String? = null
)

/**
 * The unified result object produced by ALONE Assistant.
 * Contains both structured data for dynamic visual card rendering
 * and a natural conversational response for voice/TTS output.
 */
data class AssistantResult(
    val type: ResultType,
    val title: String,
    val summary: String = "",
    val content: String? = null,
    val items: List<ResultItem> = emptyList(),
    val source: String? = null, // e.g., "Found in Files", "Found in Contacts", "From Calendar", "Live Screen", "Web Search"
    val metadata: Map<String, Any> = emptyMap(),
    val actions: List<ResultAction> = emptyList(),
    val requiresConfirmation: Boolean = false,
    val voiceExplanation: String = summary,
    val confidence: Float = 1.0f,
    val isSuccess: Boolean = true,
    val imageResId: Int? = null,
    val imageUrl: String? = null,
    val language: String? = null
) {
    companion object {
        fun conversational(message: String, voiceText: String = message): AssistantResult {
            return AssistantResult(
                type = ResultType.CONVERSATIONAL,
                title = "ALONE",
                summary = message,
                voiceExplanation = voiceText,
                source = "ALONE Brain"
            )
        }

        fun error(errorMessage: String, voiceText: String = errorMessage): AssistantResult {
            return AssistantResult(
                type = ResultType.ERROR,
                title = "Error",
                summary = errorMessage,
                voiceExplanation = voiceText,
                isSuccess = false,
                source = "System"
            )
        }
    }
}
