package com.alone.stone.conversation

/**
 * Lightweight topic stack for multi-level conversational depth and context restoration.
 * E.g. [Google CEO] -> [Sundar Pichai] -> [Career].
 * Allows "Go back to Google CEO", "return to the previous topic", "the first company", etc.
 */
class TopicStack {
    private val stack = mutableListOf<String>()

    fun push(topic: String) {
        val trimmed = topic.trim()
        if (trimmed.isBlank()) return
        // Avoid duplicate consecutive pushes
        if (stack.lastOrNull()?.equals(trimmed, ignoreCase = true) == true) return
        stack.add(trimmed)
    }

    fun peek(): String? = stack.lastOrNull()

    fun pop(): String? {
        if (stack.isEmpty()) return null
        return stack.removeAt(stack.size - 1)
    }

    fun getPreviousTopic(): String? {
        if (stack.size < 2) return null
        return stack[stack.size - 2]
    }

    fun getInitialTopic(): String? = stack.firstOrNull()

    fun findTopic(query: String): String? {
        val q = query.lowercase().trim()
        return stack.reversed().firstOrNull { it.lowercase().contains(q) || q.contains(it.lowercase()) }
    }

    fun restoreTo(topic: String): Boolean {
        val idx = stack.indexOfFirst { it.equals(topic, ignoreCase = true) || it.lowercase().contains(topic.lowercase()) }
        if (idx >= 0) {
            while (stack.size > idx + 1) {
                stack.removeAt(stack.size - 1)
            }
            return true
        }
        return false
    }

    fun clear() {
        stack.clear()
    }

    fun getAll(): List<String> = stack.toList()
}

/**
 * Manages topic transitions, continuity, and topic trees across turns.
 */
class TopicTracker(
    val topicStack: TopicStack = TopicStack()
) {
    var currentTopic: String? = null
    var previousTopic: String? = null
    val relatedTopics = mutableListOf<String>()
    val topicTransitions = mutableListOf<Pair<String, String>>()
    var topicConfidence: Float = 1.0f

    fun transitionTo(newTopic: String, isRelated: Boolean = false) {
        val trimmed = newTopic.trim()
        if (trimmed.isBlank() || trimmed.equals(currentTopic, ignoreCase = true)) return

        currentTopic?.let { old ->
            previousTopic = old
            topicTransitions.add(old to trimmed)
            if (isRelated) {
                relatedTopics.add(old)
            }
        }
        currentTopic = trimmed
        topicStack.push(trimmed)
        topicConfidence = 0.95f
    }

    fun returnToPrevious(): String? {
        val target = topicStack.getPreviousTopic()
        if (target != null) {
            topicStack.pop()
            previousTopic = currentTopic
            currentTopic = target
            return target
        }
        return null
    }

    fun isReturnToPreviousRequested(message: String): Boolean {
        val lower = message.trim().lowercase()
        return lower.contains("go back") ||
               lower.contains("return to") ||
               lower.contains("back to") ||
               lower.contains("earlier topic") ||
               lower.contains("previous topic") ||
               lower.contains("the first company") ||
               lower.contains("the first one")
    }
}
