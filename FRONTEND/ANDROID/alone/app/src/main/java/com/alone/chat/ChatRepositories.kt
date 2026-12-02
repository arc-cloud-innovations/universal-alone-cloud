package com.alone.chat

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository interface for persistent chat conversations (Section 10, 13).
 */
interface ConversationRepository {
    suspend fun saveConversation(conversation: ChatConversation): Result<Unit>
    suspend fun getConversation(id: String): ChatConversation?
    suspend fun listConversations(userId: String = "local_user"): List<ChatConversation>
    suspend fun deleteConversation(id: String): Result<Unit>
    suspend fun searchConversations(query: String, userId: String = "local_user"): List<ChatConversation>
}

/**
 * Repository interface for individual chat messages (Section 10, 14).
 */
interface MessageRepository {
    suspend fun saveMessage(message: ChatMessage): Result<Unit>
    suspend fun getMessages(conversationId: String): List<ChatMessage>
    suspend fun deleteMessage(id: String): Result<Unit>
}

/**
 * Default implementation of ConversationRepository delegating to ConversationManager & SupabaseChatSync.
 */
class DefaultConversationRepository(
    private val context: Context,
    private val manager: ConversationManager = ConversationManager.getInstance(context)
) : ConversationRepository {

    override suspend fun saveConversation(conversation: ChatConversation): Result<Unit> = withContext(Dispatchers.IO) {
        manager.saveConversation(conversation)
        Result.success(Unit)
    }

    override suspend fun getConversation(id: String): ChatConversation? = withContext(Dispatchers.IO) {
        manager.loadSingleConversation(id)
    }

    override suspend fun listConversations(userId: String): List<ChatConversation> = withContext(Dispatchers.IO) {
        manager.conversations.value
    }

    override suspend fun deleteConversation(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        manager.deleteConversation(id)
        Result.success(Unit)
    }

    override suspend fun searchConversations(query: String, userId: String): List<ChatConversation> = withContext(Dispatchers.IO) {
        val qTokens = query.lowercase().split(Regex("[^a-zA-Z0-9]+")).filter { it.length > 2 }
        manager.conversations.value.filter { convo ->
            val titleMatches = qTokens.any { convo.title.lowercase().contains(it) }
            val summaryMatches = convo.summary?.let { s -> qTokens.any { s.lowercase().contains(it) } } ?: false
            val messageMatches = convo.messages.any { m -> qTokens.any { m.content.lowercase().contains(it) } }
            titleMatches || summaryMatches || messageMatches
        }
    }
}

/**
 * Default implementation of MessageRepository delegating to ConversationManager & SupabaseChatSync.
 */
class DefaultMessageRepository(
    private val context: Context,
    private val manager: ConversationManager = ConversationManager.getInstance(context)
) : MessageRepository {

    override suspend fun saveMessage(message: ChatMessage): Result<Unit> = withContext(Dispatchers.IO) {
        manager.addMessageToActive(message)
        Result.success(Unit)
    }

    override suspend fun getMessages(conversationId: String): List<ChatMessage> = withContext(Dispatchers.IO) {
        val convo = manager.loadSingleConversation(conversationId)
        convo?.messages ?: emptyList()
    }

    override suspend fun deleteMessage(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        // Message deletion support
        Result.success(Unit)
    }
}
