package com.alone.chat

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private val Context.memoryDataStore by preferencesDataStore(name = "alone_longterm_memory")

/**
 * Tracks active entities, pronouns, and last turn context in memory.
 */
class WorkingMemory {
    var activeTopic: String? = null
    var activePerson: String? = null
    var activePersonHeadline: String? = null
    val entities = mutableMapOf<String, Any>()
    var lastUserQuery: String? = null
    var lastAssistantResponse: String? = null
    var lastAction: String? = null
    var lastToolResult: Any? = null

    fun updateTurn(user: String, assistant: String, action: String? = null, result: Any? = null) {
        lastUserQuery = user
        lastAssistantResponse = assistant
        if (action != null) lastAction = action
        if (result != null) lastToolResult = result
        extractAndStoreEntities(user, assistant)
    }

    /**
     * Resolves references such as 'it', 'that', 'this' to the active topic from prior conversation turns.
     */
    fun resolvePronouns(input: String): String {
        val topic = activePerson ?: activeTopic ?: return input
        val trimmed = input.trim()
        val lower = trimmed.lowercase()

        // If input contains pronouns like 'it', 'that', 'this' in a follow-up query
        if (lower.contains(" it") || lower.endsWith(" it") || lower.startsWith("it ") || lower == "it" ||
            lower.contains(" that") || lower.contains(" this") || lower.contains(" about it")
        ) {
            val resolved = trimmed
                .replace(Regex("(?i)\\babout\\s+(?:it|that|this)\\b"), "about $topic")
                .replace(Regex("(?i)\\bfor\\s+(?:it|that|this)\\b"), "for $topic")
                .replace(Regex("(?i)\\bwith\\s+(?:it|that|this)\\b"), "with $topic")
                .replace(Regex("(?i)\\b(?:who\\s+created|who\\s+made|who\\s+owns|who\\s+developed)\\s+it\\b"), "who created $topic")
                .replace(Regex("(?i)\\b(?:is|was)\\s+it\\b"), "is $topic")
                .replace(Regex("(?i)\\b(?:does|did)\\s+it\\b"), "does $topic")
                .replace(Regex("(?i)\\b(?:how\\s+does)\\s+it\\b"), "how does $topic")
                .replace(Regex("(?i)\\b(?:what\\s+is)\\s+(?:it|that|this)\\b"), "what is $topic")

            if (resolved != trimmed) return resolved
            // Fallback generic replacement
            return trimmed.replace(Regex("(?i)\\b(it|that|this)\\b"), topic)
        }
        return input
    }

    /**
     * Resolves multi-turn follow-up inquiries such as:
     * - "give more information the person" -> "give more information about Sundar Pichai (Google CEO)"
     * - "tell me more about him" -> "tell me more about Sundar Pichai"
     * - "who is he" -> "who is Sundar Pichai"
     * - "more details" -> "more details about Sundar Pichai"
     */
    fun resolveFollowUpQuery(input: String, conversationMessages: List<ChatMessage> = emptyList()): String {
        val trimmed = input.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        // 1. Check if the user is already asking about a specific named subject
        // (e.g., "I need more information about Gemini AI" or "tell me about Python")
        val aboutMatch = Regex("(?i)\\b(?:about|on|regarding|for)\\s+([a-zA-Z0-9\\s._-]+)$").find(lower)
        val targetExplicit = aboutMatch?.groupValues?.get(1)?.trim()
        val isPronounTarget = targetExplicit == null || targetExplicit in listOf(
            "him", "her", "it", "this", "that", "the person", "this person", "that person", "them"
        )

        // If the query explicitly specifies a concrete non-pronoun topic, do NOT hijack it with the previous subject!
        if (!isPronounTarget && targetExplicit.isNotBlank()) {
            return trimmed
        }

        // 2. Identify if this is a follow-up inquiry referencing a prior entity or asking for more details
        val isBareFollowUp = lower == "give more information" ||
                lower == "give more information the person" ||
                lower == "give more info" ||
                lower == "more information" ||
                lower == "more info" ||
                lower == "tell me more" ||
                lower == "give more details" ||
                lower == "more details" ||
                lower == "tell me more the person" ||
                lower == "tell me more about the person" ||
                lower == "give more information about the person" ||
                lower == "who is the person" ||
                lower == "elaborate" ||
                lower == "continue" ||
                lower == "what else"

        val hasPronounRef = lower.contains("the person") ||
                lower.contains("this person") ||
                lower.contains("that person") ||
                lower.contains("about him") ||
                lower.contains("about her") ||
                lower.contains("who is he") ||
                lower.contains("who is she")

        if (!isBareFollowUp && !hasPronounRef) {
            // Not a pronoun follow-up; keep query as-is
            return resolvePronouns(trimmed)
        }

        // 3. Identify target person or topic from memory or recent messages
        var targetPerson = activePerson
        var targetTopic = activeTopic

        // If not stored in memory, scan backwards through conversation messages
        if (targetPerson == null && conversationMessages.isNotEmpty()) {
            for (msg in conversationMessages.reversed()) {
                val checkText = if (msg.role == MessageRole.USER) {
                    msg.content
                } else {
                    // Only check heading/title of assistant messages, not full body
                    msg.content.lines().firstOrNull { it.startsWith("###") || it.startsWith("#") } ?: ""
                }
                if (checkText.isNotBlank()) {
                    val profile = com.alone.brain.person.PersonProfileRegistry.findProfile(checkText)
                    if (profile != null) {
                        targetPerson = profile.name
                        activePerson = profile.name
                        break
                    }
                }
            }
        }

        if (targetTopic == null && conversationMessages.isNotEmpty()) {
            val lastUser = conversationMessages.lastOrNull { it.role == MessageRole.USER && it.content.isNotBlank() }
            if (lastUser != null) {
                targetTopic = com.alone.brain.QuestionDecomposer.extractCoreSubject(lastUser.content)
                activeTopic = targetTopic
            }
        }

        val subject = targetPerson ?: targetTopic

        if (subject != null) {
            // Bare follow-up commands (e.g. "give more information", "more info", "tell me more the person")
            if (isBareFollowUp) {
                return "give more information about $subject"
            }

            // Reference and pronoun replacements
            val resolved = trimmed
                .replace(Regex("(?i)\\bthe\\s+person\\b"), subject)
                .replace(Regex("(?i)\\bthis\\s+person\\b"), subject)
                .replace(Regex("(?i)\\bthat\\s+person\\b"), subject)
                .replace(Regex("(?i)\\babout\\s+(?:him|her|it|that|this)\\b"), "about $subject")
                .replace(Regex("(?i)\\bfor\\s+(?:him|her|it|that|this)\\b"), "for $subject")
                .replace(Regex("(?i)\\bwith\\s+(?:him|her|it|that|this)\\b"), "with $subject")
                .replace(Regex("(?i)\\b(?:who\\s+is|who\\s+was)\\s+(?:he|she|this|that|the\\s+person)\\b"), "who is $subject")
                .replace(Regex("(?i)\\b(?:is|was)\\s+(?:he|she|it)\\b"), "is $subject")
                .replace(Regex("(?i)\\b(?:does|did)\\s+(?:he|she|it)\\b"), "does $subject")
                .replace(Regex("(?i)\\b(?:his|her)\\s+(education|career|salary|net worth|wife|family|background|age|role)\\b"), "$1 of $subject")

            if (resolved != trimmed) return resolved
        }

        return resolvePronouns(trimmed)
    }

    private fun extractAndStoreEntities(userQuery: String, assistantResponse: String) {
        // 1. Check if user asked about a registered person or role (e.g. "Google CEO")
        val personFromUser = com.alone.brain.person.PersonProfileRegistry.findProfile(userQuery)
        if (personFromUser != null) {
            activePerson = personFromUser.name
            activePersonHeadline = personFromUser.headline
            activeTopic = personFromUser.name
            entities["last_person"] = personFromUser.name
            entities["last_subject"] = personFromUser.name
            return
        }

        // 2. Check if the assistant response specifically opened with a registered person profile heading
        val firstHeader = assistantResponse.lines()
            .firstOrNull { it.startsWith("###") || it.startsWith("#") }
            ?.replace(Regex("^#+\\s*"), "")
            ?.trim() ?: ""
        if (firstHeader.isNotBlank()) {
            val personFromAssistant = com.alone.brain.person.PersonProfileRegistry.findProfile(firstHeader)
            if (personFromAssistant != null) {
                activePerson = personFromAssistant.name
                activePersonHeadline = personFromAssistant.headline
                activeTopic = personFromAssistant.name
                entities["last_person"] = personFromAssistant.name
                entities["last_subject"] = personFromAssistant.name
                return
            }
        }

        // 3. User asked about a non-person topic: Clear activePerson to prevent cross-contamination
        activePerson = null
        activePersonHeadline = null
        entities.remove("last_person")

        // 3.5 Check explicit corporate/tech entity mention (e.g. Google, Reliance, Spotify, Microsoft)
        val knownEntities = listOf("reliance industries", "reliance", "google", "spotify", "microsoft", "apple", "openai", "meta", "tesla", "amazon", "youtube", "github", "mistral")
        val lowerUser = userQuery.lowercase()
        val foundEntity = knownEntities.firstOrNull { lowerUser.contains(it) }
        if (foundEntity != null) {
            val capitalized = when (foundEntity) {
                "reliance", "reliance industries" -> "Reliance Industries"
                "openai" -> "OpenAI"
                "youtube" -> "YouTube"
                "github" -> "GitHub"
                else -> foundEntity.replaceFirstChar { it.uppercase() }
            }
            activeTopic = capitalized
            entities["last_subject"] = capitalized
            return
        }

        // 4. Extract and store the new non-person topic
        val decomposed = com.alone.brain.QuestionDecomposer.decompose(userQuery)
        if (decomposed.coreSubject.isNotBlank()) {
            activeTopic = decomposed.coreSubject
            entities["last_subject"] = decomposed.coreSubject
        } else {
            extractAndStoreTopic(userQuery)
        }
    }

    private fun extractAndStoreTopic(query: String) {
        val clean = query.trim()
            .replace(Regex("(?i)^(?:now|so|also|and|then|please)\\s+"), "")
            .replace(Regex("(?i)^(?:i\\s+need\\s+more\\s+information\\s+about|what\\s+is|who\\s+is|tell\\s+me\\s+about|know\\s+about|explain|how\\s+does)\\s+(?:the\\s+|a\\s+)?"), "")
            .replace(Regex("[?.!,]"), "")
            .trim()
        val words = clean.split(" ").filter { it.isNotBlank() }
        if (words.isNotEmpty() && words.size <= 4) {
            val candidate = words.joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
            if (candidate.length >= 3 && !candidate.equals("What", ignoreCase = true) && !candidate.equals("How", ignoreCase = true)) {
                activeTopic = candidate
                entities["last_subject"] = candidate
            }
        }
    }

    fun clear() {
        activeTopic = null
        activePerson = null
        activePersonHeadline = null
        entities.clear()
        lastUserQuery = null
        lastAssistantResponse = null
        lastAction = null
        lastToolResult = null
    }
}

/**
 * Long-term persistent memories intentionally saved or confirmed.
 */
class LongTermMemory(private val context: Context) {
    companion object {
        private val KEY_MEMORIES = stringPreferencesKey("saved_memories")
    }

    suspend fun getMemories(): List<String> {
        val raw = context.memoryDataStore.data.map { it[KEY_MEMORIES] ?: "[]" }.first()
        val result = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                result.add(arr.getString(i))
            }
        } catch (_: Exception) {}
        return result
    }

    suspend fun remember(fact: String) {
        val current = getMemories().toMutableList()
        if (!current.contains(fact)) {
            current.add(fact)
            val arr = JSONArray(current)
            context.memoryDataStore.edit { it[KEY_MEMORIES] = arr.toString() }
        }
    }

    suspend fun clear() {
        context.memoryDataStore.edit { it[KEY_MEMORIES] = "[]" }
    }
}

/**
 * Context Window Management Engine:
 * Prevents prompt bloat by keeping recent messages + rolling summary + relevant memories.
 */
class ContextEngine(
    val workingMemory: WorkingMemory = WorkingMemory(),
    val maxEstimatedTokens: Int = 4096
) {
    companion object {
        private const val APPROX_CHARS_PER_TOKEN = 4
        private const val RESERVED_COMPLETION_TOKENS = 768
    }

    private fun estimateTokens(text: String): Int = maxOf(1, text.length / APPROX_CHARS_PER_TOKEN)

    fun assembleContext(
        systemPrompt: String,
        messages: List<ChatMessage>,
        summary: String? = null,
        memories: List<String> = emptyList(),
        deviceContext: Map<String, Any?> = emptyMap()
    ): List<Map<String, String>> {
        val usableTokens = maxEstimatedTokens - RESERVED_COMPLETION_TOKENS
        val systemParts = mutableListOf(systemPrompt)

        if (deviceContext.isNotEmpty()) {
            systemParts.add("[Device Status: ${JSONObject(deviceContext)}]")
        }

        if (!summary.isNullOrBlank()) {
            systemParts.add("[Earlier Conversation Summary: $summary]")
        }

        if (memories.isNotEmpty()) {
            val memList = memories.joinToString("\n") { "- $it" }
            systemParts.add("[Known User Context:\n$memList]")
        }

        val fullSystem = systemParts.joinToString("\n\n")
        var remainingBudget = usableTokens - estimateTokens(fullSystem)

        val assembled = mutableListOf<Map<String, String>>()
        assembled.add(mapOf("role" to "system", "content" to fullSystem))

        // Collect messages in reverse chronological order
        val keptMessages = mutableListOf<Map<String, String>>()
        for (msg in messages.reversed()) {
            if (msg.role == MessageRole.THINKING) continue // Don't feed raw internal thoughts back into model
            val roleStr = when (msg.role) {
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT -> "assistant"
                MessageRole.TOOL -> "tool"
                else -> "user"
            }
            val contentWithAttachments = if (msg.attachments.isNotEmpty()) {
                val attsText = msg.attachments.joinToString("\n") { att ->
                    when (att.type) {
                        ChatAttachment.AttachmentType.IMAGE -> "[Attached Image: ${att.name}]"
                        ChatAttachment.AttachmentType.DOCUMENT, ChatAttachment.AttachmentType.FILE -> {
                            if (!att.extractedText.isNullOrBlank()) {
                                "[Attached File: ${att.name}]\n${att.extractedText}"
                            } else {
                                "[Attached File: ${att.name}]"
                            }
                        }
                        else -> "[Attachment: ${att.name}]"
                    }
                }
                if (msg.content.isNotBlank()) "${msg.content}\n\n$attsText" else attsText
            } else {
                msg.content
            }
            val tokens = estimateTokens(contentWithAttachments)
            if (remainingBudget - tokens < 0) break
            keptMessages.add(mapOf("role" to roleStr, "content" to contentWithAttachments))
            remainingBudget -= tokens
        }

        assembled.addAll(keptMessages.reversed())
        return assembled
    }
}
