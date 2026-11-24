package com.alone.chat

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Manages persistent chat conversations, history search, and Supabase cloud sync.
 */
class ConversationManager(private val context: Context) {

    companion object {
        private const val TAG = "ConversationManager"

        @Volatile
        private var instance: ConversationManager? = null

        fun getInstance(context: Context): ConversationManager {
            return instance ?: synchronized(this) {
                instance ?: ConversationManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val storageDir = File(context.filesDir, "alone_chats").apply { mkdirs() }
    private val indexFile = File(storageDir, "conversations_index.json")
    private val chatSync: SupabaseChatSync = SupabaseChatSync.getInstance(context)
    private val managerScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val initialConvo = ChatConversation(
        id = UUID.randomUUID().toString(),
        title = "New Chat",
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis(),
        messages = emptyList()
    )

    private val _conversations = MutableStateFlow<List<ChatConversation>>(listOf(initialConvo))
    val conversations: StateFlow<List<ChatConversation>> = _conversations.asStateFlow()

    private val _activeConversation = MutableStateFlow<ChatConversation>(initialConvo)
    val activeConversation: StateFlow<ChatConversation> = _activeConversation.asStateFlow()

    suspend fun initialize() = withContext(Dispatchers.IO) {
        loadConversations()
        // Trigger background sync with Supabase
        managerScope.launch {
            syncWithSupabase()
        }
    }

    fun createNewConversation(title: String = "New Chat"): ChatConversation {
        val newConvo = ChatConversation(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            messages = emptyList()
        )
        _activeConversation.value = newConvo
        val current = _conversations.value.toMutableList()
        current.add(0, newConvo)
        _conversations.value = current
        saveConversation(newConvo)
        saveIndex()
        return newConvo
    }

    fun selectConversation(id: String) {
        val found = _conversations.value.find { it.id == id }
        if (found != null) {
            val fullConvo = loadSingleConversation(found.id) ?: found
            _activeConversation.value = fullConvo
        }
    }

    fun addMessageToActive(message: ChatMessage) {
        val current = _activeConversation.value
        val updatedMsgs = current.messages.toMutableList()
        // If replacing streaming message with final
        val existingIndex = updatedMsgs.indexOfFirst { it.id == message.id }
        if (existingIndex >= 0) {
            updatedMsgs[existingIndex] = message
        } else {
            updatedMsgs.add(message)
        }

        // Auto-generate title if this is the first user message
        var newTitle = current.title
        if (current.title == "New Chat" && message.role == MessageRole.USER && message.content.isNotBlank()) {
            val words = message.content.trim().split(Regex("\\s+"))
            newTitle = words.take(5).joinToString(" ").replaceFirstChar { it.uppercase() }
            if (newTitle.length > 32) newTitle = newTitle.take(30) + "..."
        }

        val updated = current.copy(
            title = newTitle,
            updatedAt = System.currentTimeMillis(),
            messages = updatedMsgs
        )

        _activeConversation.value = updated

        // Update list
        val list = _conversations.value.toMutableList()
        val idx = list.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            list[idx] = updated
        } else {
            list.add(0, updated)
        }
        _conversations.value = list

        saveConversation(updated)
        saveIndex()

        // Sync upstream to Supabase in background (skip partial streaming chunks)
        if (message.status != MessageStatus.STREAMING) {
            managerScope.launch {
                chatSync.pushConversation(updated)
                chatSync.pushMessage(message)
            }
        }
    }

    fun renameConversation(id: String, newTitle: String) {
        val list = _conversations.value.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val updated = list[idx].copy(title = newTitle, updatedAt = System.currentTimeMillis())
            list[idx] = updated
            _conversations.value = list
            if (_activeConversation.value.id == id) {
                _activeConversation.value = updated
            }
            saveConversation(updated)
            saveIndex()

            managerScope.launch {
                chatSync.pushConversation(updated)
            }
        }
    }

    fun deleteConversation(id: String) {
        val list = _conversations.value.toMutableList()
        list.removeAll { it.id == id }
        _conversations.value = list

        File(storageDir, "$id.json").delete()
        saveIndex()

        // Delete from Supabase cloud
        managerScope.launch {
            chatSync.deleteRemoteConversation(id)
        }

        if (_activeConversation.value.id == id) {
            if (list.isNotEmpty()) {
                selectConversation(list.first().id)
            } else {
                createNewConversation()
            }
        }
    }

    /**
     * Synchronizes conversations bidirectionally between local storage and Supabase cloud.
     */
    suspend fun syncWithSupabase(): Int = withContext(Dispatchers.IO) {
        try {
            val result = chatSync.pullRemoteConversations()
            val remoteList = result.getOrNull() ?: return@withContext 0

            if (remoteList.isEmpty()) {
                // If remote has no conversations, push all local conversations with messages
                for (convo in _conversations.value) {
                    if (convo.messages.isNotEmpty()) {
                        chatSync.pushConversation(convo)
                    }
                }
                return@withContext _conversations.value.size
            }

            val currentLocal = _conversations.value.toMutableList()
            var changesCount = 0

            for (remote in remoteList) {
                val localIdx = currentLocal.indexOfFirst { it.id == remote.id }
                if (localIdx >= 0) {
                    val local = currentLocal[localIdx]
                    if (remote.messages.size > local.messages.size) {
                        currentLocal[localIdx] = remote
                        saveConversation(remote)
                        changesCount++
                    }
                } else {
                    currentLocal.add(remote)
                    saveConversation(remote)
                    changesCount++
                }
            }

            if (changesCount > 0) {
                currentLocal.sortByDescending { it.updatedAt }
                _conversations.value = currentLocal
                saveIndex()

                if (_activeConversation.value.messages.isEmpty() && currentLocal.isNotEmpty()) {
                    _activeConversation.value = currentLocal.first()
                }
            }

            for (local in currentLocal) {
                if (remoteList.none { it.id == local.id } && local.messages.isNotEmpty()) {
                    chatSync.pushConversation(local)
                }
            }

            Log.i(TAG, "Supabase sync complete: $changesCount conversations updated")
            changesCount
        } catch (e: Exception) {
            Log.w(TAG, "Supabase sync notice: ${e.message}")
            0
        }
    }

    fun searchConversations(query: String): List<ChatConversation> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return _conversations.value

        return _conversations.value.filter { convo ->
            convo.title.lowercase().contains(q) ||
            convo.messages.any { it.content.lowercase().contains(q) }
        }
    }

    private fun loadConversations() {
        if (!indexFile.exists()) {
            return
        }

        try {
            val jsonStr = indexFile.readText()
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<ChatConversation>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.getString("id")
                val title = obj.optString("title", "Chat")
                val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                val updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                val summary = if (obj.has("summary") && !obj.isNull("summary")) obj.getString("summary") else null
                val activeTopic = if (obj.has("activeTopic") && !obj.isNull("activeTopic")) obj.getString("activeTopic") else null
                val projectId = if (obj.has("projectId") && !obj.isNull("projectId")) obj.getString("projectId") else null
                val full = loadSingleConversation(id)
                list.add(
                    full ?: ChatConversation(
                        id = id,
                        title = title,
                        createdAt = createdAt,
                        updatedAt = updatedAt,
                        summary = summary,
                        activeTopic = activeTopic,
                        projectId = projectId
                    )
                )
            }
            _conversations.value = list
            if (list.isNotEmpty()) {
                _activeConversation.value = list.first()
            } else {
                createNewConversation()
            }
        } catch (_: Exception) {
            createNewConversation()
        }
    }

    fun loadSingleConversation(id: String): ChatConversation? {
        val file = File(storageDir, "$id.json")
        if (!file.exists()) return null
        return try {
            val json = JSONObject(file.readText())
            val msgArr = json.optJSONArray("messages") ?: JSONArray()
            val msgs = mutableListOf<ChatMessage>()
            for (i in 0 until msgArr.length()) {
                val m = msgArr.getJSONObject(i)
                val modelName = if (m.has("model") && !m.isNull("model")) m.getString("model") else null
                msgs.add(
                    ChatMessage(
                        id = m.getString("id"),
                        conversationId = id,
                        role = MessageRole.valueOf(m.optString("role", "USER")),
                        content = m.optString("content", ""),
                        status = MessageStatus.valueOf(m.optString("status", "SUCCESS")),
                        timestamp = m.optLong("timestamp", System.currentTimeMillis()),
                        model = modelName
                    )
                )
            }
            val convoSummary = if (json.has("summary") && !json.isNull("summary")) json.getString("summary") else null
            val activeTopic = if (json.has("activeTopic") && !json.isNull("activeTopic")) json.getString("activeTopic") else null
            val projectId = if (json.has("projectId") && !json.isNull("projectId")) json.getString("projectId") else null
            ChatConversation(
                id = json.getString("id"),
                title = json.optString("title", "Chat"),
                createdAt = json.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = json.optLong("updatedAt", System.currentTimeMillis()),
                summary = convoSummary,
                messages = msgs,
                activeTopic = activeTopic,
                projectId = projectId
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveConversation(convo: ChatConversation) {
        val file = File(storageDir, "${convo.id}.json")
        try {
            val json = JSONObject().apply {
                put("id", convo.id)
                put("title", convo.title)
                put("createdAt", convo.createdAt)
                put("updatedAt", convo.updatedAt)
                put("summary", convo.summary)
                put("activeTopic", convo.activeTopic)
                put("projectId", convo.projectId)
                val arr = JSONArray()
                for (m in convo.messages) {
                    arr.put(JSONObject().apply {
                        put("id", m.id)
                        put("role", m.role.name)
                        put("content", m.content)
                        put("status", m.status.name)
                        put("timestamp", m.timestamp)
                        put("model", m.model)
                    })
                }
                put("messages", arr)
            }
            file.writeText(json.toString())
        } catch (_: Exception) {}
    }

    private fun saveIndex() {
        try {
            val arr = JSONArray()
            for (c in _conversations.value) {
                arr.put(JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("createdAt", c.createdAt)
                    put("updatedAt", c.updatedAt)
                    put("summary", c.summary)
                    put("activeTopic", c.activeTopic)
                    put("projectId", c.projectId)
                })
            }
            indexFile.writeText(arr.toString())
        } catch (_: Exception) {}
    }
}
