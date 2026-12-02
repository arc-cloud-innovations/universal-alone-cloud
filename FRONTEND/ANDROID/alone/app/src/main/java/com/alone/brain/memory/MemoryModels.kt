package com.alone.brain.memory

import java.util.UUID

/**
 * Structured Memory Types supported by ALONE and Stone 1.0 (Section 15).
 */
enum class MemoryType {
    FACT,
    PREFERENCE,
    GOAL,
    INTEREST,
    PROJECT,
    TASK,
    EPISODE,
    RELATIONSHIP,
    CONTEXT,
    INSTRUCTION
}

/**
 * 6-Level Memory Hierarchy (Section 4).
 */
enum class MemoryLevel {
    WORKING,     // Level 1: Immediate conversation context
    SESSION,     // Level 2: Current chat session
    EPISODIC,    // Level 3: Meaningful past events
    SEMANTIC,    // Level 4: Stable user traits and preferences
    PROJECT,     // Level 5: Project-isolated memory
    TASK         // Level 6: Unfinished and ongoing tasks
}

/**
 * Core Structured Memory Item (Section 15, 44, 45, 46).
 */
data class MemoryItem(
    val id: String = UUID.randomUUID().toString(),
    val userId: String = "local_user",
    val type: MemoryType = MemoryType.FACT,
    val level: MemoryLevel = MemoryLevel.SEMANTIC,
    val content: String,
    val structuredData: Map<String, Any?> = emptyMap(),
    val sourceMessageId: String? = null,
    val sourceConversationId: String? = null,
    val projectId: String? = null,
    val importance: Float = 0.5f,
    val confidence: Float = 1.0f,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val expiresAt: Long? = null,
    val isUserCreated: Boolean = false,
    val isUserEditable: Boolean = true,
    val isDeleted: Boolean = false
)

/**
 * Project-specific isolated memory entity (Section 8, 50).
 */
data class ProjectItem(
    val id: String = UUID.randomUUID().toString(),
    val userId: String = "local_user",
    val name: String,
    val description: String = "",
    val architecture: String = "",
    val metadata: Map<String, Any?> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Task memory item for unfinished / ongoing workflows (Section 9, 51).
 */
data class TaskItem(
    val id: String = UUID.randomUUID().toString(),
    val userId: String = "local_user",
    val title: String,
    val status: String = "in_progress", // "in_progress", "completed", "paused", "cancelled"
    val projectId: String? = null,
    val nextStep: String? = null,
    val metadata: Map<String, Any?> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Structured Conversation Summary (Section 29).
 */
data class ConversationSummaryItem(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val userId: String = "local_user",
    val summary: String,
    val keyEntities: List<String> = emptyList(),
    val keyTopics: List<String> = emptyList(),
    val userGoal: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Memory Lifecycle Event for audit and debug observability (Section 58).
 */
data class MemoryEvent(
    val id: String = UUID.randomUUID().toString(),
    val memoryId: String,
    val eventType: String, // CREATED, UPDATED, MERGED, ACCESSED, EXPIRED, DELETED, CONFLICTED
    val timestamp: Long = System.currentTimeMillis(),
    val details: String = ""
)
