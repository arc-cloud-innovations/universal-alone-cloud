package com.alone.chat

enum class TaskCategory {
    CHAT,
    QUESTION,
    REASONING,
    CODING,
    SUMMARIZATION,
    TRANSLATION,
    DEVICE_ACTION,
    APP_ACTION,
    SEARCH,
    IMAGE_ANALYSIS,
    FILE_ANALYSIS,
    AGENT_TASK,
    CLARIFICATION
}

object TaskClassifier {

    private val GREETING_TRIGGERS = listOf(
        "hello", "hi", "hey", "how are you", "good morning", "good evening",
        "good afternoon", "how's it going", "how are you today", "నమస్కారం", "బాగున్నారా"
    )

    private val APP_ACTION_REGEX = Regex("(?i)^\\s*(open|launch|start|run|open up|ఓపెన్ చేయండి|ఓపెన్)\\s+([a-zA-Z0-9\\s]+)")
    private val TELUGU_APP_ACTION_REGEX = Regex("(?i)([a-zA-Z0-9\\s]+)\\s+(ఓపెన్ చేయండి|ఓపెన్ చెయ్యి|ఓపెన్)")
    private val SEARCH_REGEX = Regex("(?i)^\\s*(search|find|look up|వెతకండి|సెర్చ్)\\s+(?:for\\s+)?(.+)")

    private val DEVICE_ACTION_KEYWORDS = listOf(
        "battery", "flashlight", "torch", "wifi", "bluetooth", "volume",
        "brightness", "settings", "storage", "ram", "బ్యాటరీ", "ఫ్లాష్‌లైట్"
    )
    private val CODING_KEYWORDS = listOf(
        "write a python", "write python", "write a script", "write kotlin", "write code",
        "function", "coroutine", "algorithm", "debug this", "refactor", "bug", "compiler",
        "regex to", "sql query", "fix this code", "parse json"
    )
    private val REASONING_KEYWORDS = listOf(
        "compare", "difference between", "pros and cons", "evaluate",
        "step by step", "reason", "tradeoffs", "why does", "analyze deeply"
    )
    private val SUMMARIZE_KEYWORDS = listOf(
        "summarize", "summary", "tldr", "briefly explain", "short summary", "సంగ్రహం"
    )
    private val TRANSLATION_KEYWORDS = listOf(
        "translate", "meaning in telugu", "meaning in english", "తెలుగులోకి", "ఇంగ్లీషులోకి"
    )
    private val CLARIFICATION_TRIGGERS = listOf(
        "it", "that", "open it", "do it", "play it", "send it", "అది ఓపెన్ చెయ్యి"
    )

    fun classify(text: String, hasAttachments: Boolean = false, hasImages: Boolean = false): TaskCategory {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return TaskCategory.CHAT

        if (hasImages) return TaskCategory.IMAGE_ANALYSIS
        if (hasAttachments) return TaskCategory.FILE_ANALYSIS

        val lower = trimmed.lowercase()

        // 1. Ambiguous single-word or pure pronoun triggers
        if (CLARIFICATION_TRIGGERS.any { it.equals(lower, ignoreCase = true) }) {
            return TaskCategory.CLARIFICATION
        }

        // 2. Greetings and conversational openers
        if (GREETING_TRIGGERS.any { lower.startsWith(it) || lower == it }) {
            return TaskCategory.CHAT
        }

        // 3. Multi-step complex agent actions (e.g., "Open YouTube and search for Telugu songs")
        if ((lower.contains("open") || lower.contains("ఓపెన్")) && (lower.contains(" and search ") || lower.contains(" కోసం వెతుకు ") || lower.contains(" పాటలు "))) {
            return TaskCategory.AGENT_TASK
        }

        if (lower.contains("research") && lower.contains("and compare")) {
            return TaskCategory.AGENT_TASK
        }

        // 4. App actions (English and Telugu)
        if (lower.contains("ఓపెన్") || lower.contains("launch") || APP_ACTION_REGEX.containsMatchIn(trimmed)) {
            return TaskCategory.APP_ACTION
        }

        // 5. Search
        if (SEARCH_REGEX.containsMatchIn(trimmed)) {
            return TaskCategory.SEARCH
        }

        // 6. Device queries and actions (e.g. "What is my battery level?", "Turn on flashlight")
        if (DEVICE_ACTION_KEYWORDS.any { lower.contains(it) }) {
            if (lower.contains("how does a") || lower.contains("explain lithium") || lower.contains("what is a battery")) {
                return TaskCategory.QUESTION
            }
            return TaskCategory.DEVICE_ACTION
        }

        // 7. Reasoning
        if (REASONING_KEYWORDS.any { lower.contains(it) }) {
            return TaskCategory.REASONING
        }

        // 8. Code requests
        if (CODING_KEYWORDS.any { lower.contains(it) }) {
            return TaskCategory.CODING
        }

        // 9. Summarization
        if (SUMMARIZE_KEYWORDS.any { lower.contains(it) }) {
            return TaskCategory.SUMMARIZATION
        }

        // 10. Translation
        if (TRANSLATION_KEYWORDS.any { lower.contains(it) }) {
            return TaskCategory.TRANSLATION
        }

        // 11. Standard question
        if (lower.startsWith("what") || lower.startsWith("how") || lower.startsWith("why") ||
            lower.startsWith("who") || lower.startsWith("when") || lower.startsWith("where") ||
            lower.startsWith("can you explain") || lower.endsWith("?") || lower.contains("ఏమిటి")
        ) {
            return TaskCategory.QUESTION
        }

        return TaskCategory.CHAT
    }
}
