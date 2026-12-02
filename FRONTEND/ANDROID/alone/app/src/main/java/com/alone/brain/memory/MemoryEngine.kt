package com.alone.brain.memory

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Master Memory Intelligence Engine (Section 2, 4, 16, 17, 18).
 * Manages the 6 memory levels, explicit user commands, background extraction,
 * duplicate merging, conflict resolution, and cloud synchronization.
 */
class MemoryEngine(
    private val context: Context? = null,
    val repository: MemoryRepository = PersistentMemoryRepository(context),
    private val analyzer: MemoryAnalyzer = MemoryAnalyzer(),
    private val retriever: MemoryRetriever = MemoryRetriever(),
    private val merger: MemoryMerger = MemoryMerger(),
    private val conflictResolver: MemoryConflictResolver = MemoryConflictResolver(),
    val policy: MemoryPolicy = MemoryPolicy()
) {

    companion object {
        private const val TAG = "MemoryEngine"

        @Volatile
        private var instance: MemoryEngine? = null

        fun getInstance(context: Context): MemoryEngine {
            return instance ?: synchronized(this) {
                instance ?: MemoryEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // Level 1: Working Memory (In-Memory immediate turn context)
    var activeTopic: String? = null
    var activeEntity: String? = null
    var activeProject: String? = null
    var userGoal: String? = null

    // Level 2: Session Memory
    val sessionEntities = mutableListOf<String>()
    val sessionFacts = mutableListOf<String>()

    /**
     * Intercepts explicit memory commands (Remember, Forget, Inquiry) before calling model.
     * Returns a direct user-friendly confirmation if handled, or null to proceed normally.
     */
    suspend fun handleExplicitCommand(
        userMessage: String,
        userId: String = "local_user"
    ): String? = withContext(Dispatchers.IO) {
        val result = analyzer.analyzeCommand(userMessage, userId, activeProject)
        when (result) {
            is MemoryCommandResult.ExplicitRemember -> {
                saveMemory(result.memory)
                "I will remember that: \"${result.memory.content}\""
            }
            is MemoryCommandResult.ExplicitForget -> {
                if (result.isClearAll) {
                    repository.clearAll(userId)
                    "I have cleared all your saved memories."
                } else if (result.isProjectClear) {
                    val count = repository.deleteMemoriesByProject(result.targetPattern, userId)
                    "I have forgotten all memories for project \"${result.targetPattern}\" ($count memories removed)."
                } else {
                    val all = repository.listMemories(userId)
                    var deletedCount = 0
                    for (m in all) {
                        if (m.content.contains(result.targetPattern, ignoreCase = true) ||
                            result.targetPattern.contains(m.content, ignoreCase = true)
                        ) {
                            repository.deleteMemory(m.id)
                            deletedCount++
                        }
                    }
                    if (deletedCount > 0) {
                        "I have forgotten that."
                    } else {
                        "I didn't find any saved memory matching that."
                    }
                }
            }
            is MemoryCommandResult.Inquiry -> {
                val all = repository.listMemories(userId)
                if (all.isEmpty()) {
                    "I don't have that information in my saved memory."
                } else {
                    val relevant = retriever.searchDirect(userMessage, all)
                    if (relevant.isNotEmpty()) {
                        formatInquiryResponse(userMessage, relevant)
                    } else {
                        "I don't have that information in my saved memory."
                    }
                }
            }
            MemoryCommandResult.None -> {
                val lower = userMessage.lowercase().trim()
                val isPersonalInquiry = (lower.startsWith("what ") || lower.startsWith("who ") || lower.startsWith("where ") || lower.startsWith("tell me ")) &&
                    (lower.contains(" i ") || lower.contains(" my ") || lower.contains(" me") || lower.contains(" am i") || lower.contains(" we ") || lower.contains(" our ") || lower.contains("stone"))
                if (isPersonalInquiry) {
                    val all = repository.listMemories(userId)
                    if (all.isNotEmpty()) {
                        val relevant = retriever.searchDirect(userMessage, all)
                        if (relevant.isNotEmpty()) {
                            return@withContext formatInquiryResponse(userMessage, relevant)
                        }
                    }
                }
                null
            }
        }
    }

    private fun formatInquiryResponse(userMessage: String, memories: List<MemoryItem>): String {
        if (memories.isEmpty()) {
            return "I don't have that information in my saved memory."
        }
        val top = memories.first()
        val fact = top.content.trim()
        val lowerMsg = userMessage.lowercase()

        // 1. "What is my project called?" or "What was the name of my project/assistant?"
        if (lowerMsg.contains("project called") || lowerMsg.contains("name of my")) {
            val projName = top.structuredData["project_name"] as? String
            if (projName != null) {
                return projName
            }
        }

        // 2. "What am I building?" / "What are we building?" / "What is my project?"
        if (lowerMsg.contains("building") || lowerMsg.contains("working on") || lowerMsg.contains("project")) {
            val projName = top.structuredData["project_name"] as? String
            if (projName != null) {
                return "You are building $projName."
            }
            val buildMatch = Regex("(?i)(?:building|developing|creating|working on)\\s+(?:an?\\s+)?(?:called|named)?\\s*([a-zA-Z0-9_\\-\\s]+)").find(fact)
            if (buildMatch != null) {
                val target = buildMatch.groupValues[1].trim().trimEnd('.', '!', '?')
                return "You are building $target."
            }
            if (fact.startsWith("I am building", ignoreCase = true)) {
                return "You are " + fact.substring(5).trim()
            }
            if (fact.startsWith("User is building", ignoreCase = true)) {
                return "You are " + fact.substring(8).trim()
            }
            if (fact.startsWith("User is developing", ignoreCase = true)) {
                return "You are " + fact.substring(8).trim()
            }
        }

        // 3. Company inquiry: "What is my company?" / "Where do I work?"
        if (lowerMsg.contains("company") || lowerMsg.contains("work")) {
            val compName = top.structuredData["company_name"] as? String
            if (compName != null) {
                return "Your company is $compName."
            }
            val compMatch = Regex("(?i)(?:company\\s+(?:is|called|name\\s+is)|work\\s+at)\\s+([a-zA-Z0-9_\\-\\s,\\.]+)").find(fact)
            if (compMatch != null) {
                val comp = compMatch.groupValues[1].trim().trimEnd('.', '!', '?')
                return "Your company is $comp."
            }
            if (fact.startsWith("My company", ignoreCase = true)) {
                return "Your " + fact.substring(3).trim()
            }
        }

        // 4. Entity identity inquiry: "What is Stone?", "Who is X?"
        val entityMatch = Regex("(?i)^what\\s+is\\s+([a-zA-Z0-9_\\-]+)\\??$").find(userMessage.trim())
        if (entityMatch != null) {
            val entity = entityMatch.groupValues[1].trim()
            if (fact.contains(entity, ignoreCase = true)) {
                return fact
            }
        }

        // 5. 1st person to 2nd person transformation
        var formatted = fact
        if (formatted.startsWith("I am ", ignoreCase = true)) {
            formatted = "You are " + formatted.substring(5).trim()
        } else if (formatted.startsWith("I'm ", ignoreCase = true)) {
            formatted = "You are " + formatted.substring(4).trim()
        } else if (formatted.startsWith("My ", ignoreCase = true)) {
            formatted = "Your " + formatted.substring(3).trim()
        } else if (formatted.startsWith("I prefer ", ignoreCase = true)) {
            formatted = "You prefer " + formatted.substring(9).trim()
        } else if (formatted.startsWith("I like ", ignoreCase = true)) {
            formatted = "You like " + formatted.substring(7).trim()
        } else if (formatted.startsWith("User is ", ignoreCase = true)) {
            formatted = "You are " + formatted.substring(8).trim()
        }

        return if (formatted.endsWith(".")) formatted else "$formatted."
    }

    /**
     * Saves a memory item, executing duplicate merging and conflict resolution (Section 42, 43).
     */
    suspend fun saveMemory(incoming: MemoryItem): MemoryItem = withContext(Dispatchers.IO) {
        val existing = repository.listMemories(incoming.userId, incoming.projectId)

        // 1. Check for conflicts first (Section 43)
        val conflicting = existing.firstOrNull { conflictResolver.detectConflict(incoming, it) }
        if (conflicting != null) {
            val resolved = conflictResolver.resolveConflict(conflicting, incoming)
            repository.saveMemory(resolved)
            return@withContext resolved
        }

        // 2. Check for duplicates (Section 42)
        val duplicate = merger.findDuplicate(incoming, existing)
        if (duplicate != null) {
            val merged = merger.merge(duplicate, incoming)
            repository.saveMemory(merged)
            return@withContext merged
        }

        // 3. New memory
        repository.saveMemory(incoming)
        incoming
    }

    /**
     * Retrieves relevant memories for the current message and context without context bloat (Section 19).
     */
    suspend fun getRelevantMemories(
        currentMessage: String,
        userId: String = "local_user"
    ): List<MemoryItem> = withContext(Dispatchers.IO) {
        if (!policy.isMemoryEnabled) return@withContext emptyList()
        val all = repository.listMemories(userId)
        retriever.retrieveRelevant(
            availableMemories = all,
            currentMessage = currentMessage,
            activeTopic = activeTopic,
            activeEntities = sessionEntities,
            activeProject = activeProject,
            userGoal = userGoal
        )
    }

    /**
     * Asynchronously analyzes a completed turn and extracts long-term candidate memories (Section 41).
     */
    fun analyzeAndPersistTurn(
        userMessage: String,
        assistantResponse: String,
        conversationId: String? = null,
        userId: String = "local_user"
    ) {
        if (!policy.saveUsefulMemoriesAutomatically) return

        engineScope.launch {
            try {
                val candidates = analyzer.extractCandidates(userMessage, assistantResponse, userId, conversationId)
                for (cand in candidates) {
                    if (policy.shouldPersist(cand) && !policy.containsSensitiveData(cand.content)) {
                        saveMemory(cand)
                        Log.d(TAG, "Auto-persisted memory: ${cand.content}")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error in auto memory analysis: ${e.message}")
            }
        }
    }

    /**
     * Triggers synchronization with Supabase cloud database.
     */
    fun triggerSync() {
        engineScope.launch {
            try {
                repository.syncWithSupabase()
            } catch (e: Exception) {
                Log.w(TAG, "Supabase sync notice: ${e.message}")
            }
        }
    }
}
