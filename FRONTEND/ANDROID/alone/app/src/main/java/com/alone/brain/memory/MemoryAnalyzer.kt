package com.alone.brain.memory

import java.util.UUID

sealed class MemoryCommandResult {
    data class ExplicitRemember(val memory: MemoryItem) : MemoryCommandResult()
    data class ExplicitForget(val targetPattern: String, val isClearAll: Boolean = false, val isProjectClear: Boolean = false) : MemoryCommandResult()
    data class Inquiry(val subject: String) : MemoryCommandResult()
    object None : MemoryCommandResult()
}

/**
 * Memory Analyzer for explicit memory commands and automatic background memory extraction (Sections 16, 17, 41).
 */
class MemoryAnalyzer {

    companion object {
        // Regex patterns for explicit remember commands
        private val REMEMBER_PATTERNS = listOf(
            Regex("(?i)^remember\\s+that\\s+(.+)$"),
            Regex("(?i)^please\\s+remember\\s+(?:that\\s+)?(.+)$"),
            Regex("(?i)^keep\\s+this\\s+in\\s+memory[:\\s]+(.+)$"),
            Regex("(?i)^don't\\s+forget\\s+(?:that\\s+)?(.+)$"),
            Regex("(?i)^remember[:\\s]+(.+)$"),
            // Multilingual / suffix patterns: "X, remember this", "X, remember that"
            Regex("(?i)^(.+?),\\s*remember\\s+(?:this|that)$"),
            Regex("(?i)^(.+?)\\s+remember\\s+that$")
        )

        // Regex patterns for explicit forget / delete commands
        private val FORGET_PATTERNS = listOf(
            Regex("(?i)^forget\\s+that\\s+(.+)$"),
            Regex("(?i)^forget\\s+this$"),
            Regex("(?i)^delete\\s+this\\s+memory$"),
            Regex("(?i)^forget\\s+everything\\s+about\\s+(?:this\\s+project|project\\s+(.+)|(.+))$"),
            Regex("(?i)^clear\\s+my\\s+memory$"),
            Regex("(?i)^clear\\s+all\\s+memories$")
        )

        // Inquiry patterns
        private val INQUIRY_PATTERNS = listOf(
            Regex("(?i)^what\\s+do\\s+you\\s+remember(?:\\s+about\\s+(?:me|this|everything|my\\s+project|(.+)))?\\??$"),
            Regex("(?i)^what\\s+do\\s+you\\s+know(?:\\s+about\\s+(?:this\\s+project|my\\s+project|me|(.+)))?\\??$"),
            Regex("(?i)^(?:do\\s+you\\s+remember|tell\\s+me)\\s+(?:what|who|where)\\s+(.+)\\??$"),
            Regex("(?i)^what\\s+(?:am\\s+i|are\\s+we)\\s+(?:building|working\\s+on|developing|creating|doing)\\??$"),
            Regex("(?i)^what\\s+project\\s+(?:am\\s+i|are\\s+we)\\s+(?:building|working\\s+on|developing|creating)\\??$"),
            Regex("(?i)^what\\s+(?:is|was)\\s+(?:the\\s+name\\s+of\\s+)?my\\s+(?:assistant|project|company|startup|app|preference)\\??$"),
            Regex("(?i)^what\\s+(?:is|was)\\s+my\\s+(?:project|company|startup|app)\\s+called\\??$"),
            Regex("(?i)^where\\s+do\\s+i\\s+work\\??$"),
            Regex("(?i)^who\\s+am\\s+i\\??$"),
            Regex("(?i)^what\\s+is\\s+stone\\??$"),
            Regex("(?i)^what\\s+are\\s+my\\s+preferences\\??$"),
            Regex("(?i)^what\\s+did\\s+i\\s+tell\\s+you\\s+about\\s+(.+)\\??$")
        )
    }

    /**
     * Inspects a user message for explicit memory commands (Remember, Forget, Inquiry).
     */
    fun analyzeCommand(message: String, userId: String = "local_user", currentProjectId: String? = null): MemoryCommandResult {
        val trimmed = message.trim().trimEnd('.', '!', '?', ' ')
        val lower = trimmed.lowercase()

        // 1. Check Forget / Clear commands
        if (lower == "clear my memory" || lower == "clear all memories") {
            return MemoryCommandResult.ExplicitForget("", isClearAll = true)
        }
        if (lower.startsWith("forget everything about")) {
            val proj = trimmed.substringAfter("forget everything about").trim()
            return MemoryCommandResult.ExplicitForget(proj, isProjectClear = true)
        }
        for (pattern in FORGET_PATTERNS) {
            val match = pattern.find(trimmed)
            if (match != null) {
                val target = match.groupValues.getOrNull(1)?.trim() ?: ""
                return MemoryCommandResult.ExplicitForget(target)
            }
        }

        // 2. Check Remember commands
        for (pattern in REMEMBER_PATTERNS) {
            val match = pattern.find(trimmed)
            if (match != null) {
                val fact = match.groupValues[1].trim()
                if (fact.isNotBlank()) {
                    val (type, level, structured) = classifyMemoryContent(fact)
                    val memory = MemoryItem(
                        id = UUID.randomUUID().toString(),
                        userId = userId,
                        type = type,
                        level = level,
                        content = fact,
                        structuredData = structured,
                        projectId = currentProjectId,
                        importance = 0.98f,
                        confidence = 1.0f,
                        isUserCreated = true
                    )
                    return MemoryCommandResult.ExplicitRemember(memory)
                }
            }
        }

        // 3. Check Inquiry commands
        for (pattern in INQUIRY_PATTERNS) {
            val match = pattern.find(trimmed)
            if (match != null) {
                val subject = match.groupValues.getOrNull(1)?.trim() ?: "user"
                return MemoryCommandResult.Inquiry(subject)
            }
        }

        return MemoryCommandResult.None
    }

    /**
     * Extracts automatic candidate memories from a completed conversation turn (Section 16, 41).
     * Filters out ephemeral chatter ("I had coffee today") unless explicit.
     */
    fun extractCandidates(
        userMessage: String,
        assistantResponse: String,
        userId: String = "local_user",
        conversationId: String? = null
    ): List<MemoryItem> {
        val trimmed = userMessage.trim()
        val lower = trimmed.lowercase()
        val candidates = mutableListOf<MemoryItem>()

        // Project identification: "I am building an Android assistant called ALONE" / "My project is Stone 1.0"
        val projectMatch = Regex("(?i)\\b(?:building|developing|creating|working on)\\s+(?:an?\\s+)?([a-zA-Z0-9\\s._-]+?)\\s+(?:named|called)\\s+([a-zA-Z0-9._-]+)\\b").find(trimmed)
        if (projectMatch != null) {
            val desc = projectMatch.groupValues[1].trim()
            val name = projectMatch.groupValues[2].trim()
            candidates.add(
                MemoryItem(
                    userId = userId,
                    type = MemoryType.PROJECT,
                    level = MemoryLevel.PROJECT,
                    content = "User is developing $name ($desc)",
                    structuredData = mapOf("project_name" to name, "description" to desc),
                    sourceConversationId = conversationId,
                    importance = 0.90f,
                    confidence = 0.95f
                )
            )
        }

        // Direct preference: "I prefer Kotlin", "I prefer dark mode"
        val prefMatch = Regex("(?i)^i\\s+prefer\\s+([a-zA-Z0-9\\s._-]+)$").find(trimmed)
        if (prefMatch != null) {
            val pref = prefMatch.groupValues[1].trim()
            candidates.add(
                MemoryItem(
                    userId = userId,
                    type = MemoryType.PREFERENCE,
                    level = MemoryLevel.SEMANTIC,
                    content = "User prefers $pref",
                    structuredData = mapOf("preference" to pref),
                    sourceConversationId = conversationId,
                    importance = 0.85f,
                    confidence = 0.90f
                )
            )
        }

        // Relationship: "Stone is the intelligence core of ALONE"
        val relMatch = Regex("(?i)\\b([a-zA-Z0-9._-]+)\\s+(?:powers|is the intelligence core of|is the backend for)\\s+([a-zA-Z0-9._-]+)\\b").find(trimmed)
        if (relMatch != null) {
            val entityA = relMatch.groupValues[1].trim()
            val entityB = relMatch.groupValues[2].trim()
            candidates.add(
                MemoryItem(
                    userId = userId,
                    type = MemoryType.RELATIONSHIP,
                    level = MemoryLevel.SEMANTIC,
                    content = "$entityA powers $entityB",
                    structuredData = mapOf("source" to entityA, "target" to entityB, "relation" to "powers"),
                    sourceConversationId = conversationId,
                    importance = 0.92f,
                    confidence = 0.95f
                )
            )
        }

        return candidates
    }

    private fun classifyMemoryContent(fact: String): Triple<MemoryType, MemoryLevel, Map<String, Any?>> {
        val lower = fact.lowercase()
        return when {
            lower.contains("project is called") || lower.contains("project name is") || lower.contains("my project is") -> {
                val name = fact.substringAfterLast("is").replace(Regex("(?i)called"), "").trim()
                Triple(MemoryType.PROJECT, MemoryLevel.PROJECT, mapOf("project_name" to name))
            }
            lower.contains("building") || lower.contains("developing") || lower.contains("creating") || lower.contains("working on") -> {
                val match = Regex("(?i)(?:building|developing|creating|working on)\\s+(?:an?\\s+)?(?:called|named)?\\s*([a-zA-Z0-9_\\-\\s]+)").find(fact)
                val name = match?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', '!', '?') ?: fact
                Triple(MemoryType.PROJECT, MemoryLevel.PROJECT, mapOf("project_name" to name, "action" to "building"))
            }
            lower.contains("company") || lower.contains("work at") -> {
                val match = Regex("(?i)(?:company\\s+(?:is|called|name\\s+is)|work\\s+at)\\s+([a-zA-Z0-9_\\-\\s,\\.]+)").find(fact)
                val comp = match?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', '!', '?') ?: fact
                Triple(MemoryType.FACT, MemoryLevel.SEMANTIC, mapOf("company_name" to comp))
            }
            lower.contains("prefer") || lower.contains("like to") -> {
                Triple(MemoryType.PREFERENCE, MemoryLevel.SEMANTIC, emptyMap())
            }
            lower.contains("goal is") || lower.contains("trying to") -> {
                Triple(MemoryType.GOAL, MemoryLevel.SESSION, emptyMap())
            }
            lower.contains("task") || lower.contains("todo") || lower.contains("implement") -> {
                Triple(MemoryType.TASK, MemoryLevel.TASK, emptyMap())
            }
            else -> {
                Triple(MemoryType.FACT, MemoryLevel.SEMANTIC, emptyMap())
            }
        }
    }
}
