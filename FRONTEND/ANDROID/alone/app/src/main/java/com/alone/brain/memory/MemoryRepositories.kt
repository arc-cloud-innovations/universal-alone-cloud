package com.alone.brain.memory

import android.content.Context
import android.util.Log
import com.alone.auth.SupabaseAuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

interface MemoryRepository {
    suspend fun saveMemory(memory: MemoryItem): Result<MemoryItem>
    suspend fun getMemory(id: String): MemoryItem?
    suspend fun listMemories(userId: String = "local_user", projectId: String? = null, includeDeleted: Boolean = false): List<MemoryItem>
    suspend fun searchMemories(query: String, userId: String = "local_user", projectId: String? = null): List<MemoryItem>
    suspend fun deleteMemory(id: String): Boolean
    suspend fun deleteMemoriesByProject(projectId: String, userId: String = "local_user"): Int
    suspend fun clearAll(userId: String = "local_user"): Boolean
    suspend fun syncWithSupabase(): Int
}

interface TaskRepository {
    suspend fun saveTask(task: TaskItem): Result<TaskItem>
    suspend fun getTask(id: String): TaskItem?
    suspend fun listTasks(userId: String = "local_user", projectId: String? = null, status: String? = null): List<TaskItem>
    suspend fun updateTaskStatus(id: String, status: String, nextStep: String? = null): Boolean
    suspend fun deleteTask(id: String): Boolean
    suspend fun syncWithSupabase(): Int
}

interface ProjectRepository {
    suspend fun saveProject(project: ProjectItem): Result<ProjectItem>
    suspend fun getProject(id: String): ProjectItem?
    suspend fun getProjectByName(name: String, userId: String = "local_user"): ProjectItem?
    suspend fun listProjects(userId: String = "local_user"): List<ProjectItem>
    suspend fun deleteProject(id: String): Boolean
    suspend fun syncWithSupabase(): Int
}

/**
 * Production-grade Persistent Memory Repository with Local JSON cache + Supabase Cloud Database sync (Section 10, 11).
 */
class PersistentMemoryRepository(
    private val context: Context? = null
) : MemoryRepository {

    companion object {
        private const val TAG = "PersistentMemoryRepo"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    private val inMemoryStore = mutableListOf<MemoryItem>()
    private val storageDir: File? = context?.let { File(it.filesDir, "alone_memories").apply { mkdirs() } }
    private val memoryFile: File? = storageDir?.let { File(it, "memories.json") }

    private val authManager: SupabaseAuthManager? = context?.let { SupabaseAuthManager.getInstance(it) }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        if (memoryFile != null && memoryFile.exists()) {
            try {
                val content = memoryFile.readText()
                val arr = JSONArray(content)
                synchronized(inMemoryStore) {
                    inMemoryStore.clear()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        inMemoryStore.add(fromJson(obj))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error loading memories from disk: ${e.message}")
            }
        }
    }

    private fun saveToDisk() {
        if (memoryFile != null) {
            try {
                val arr = JSONArray()
                synchronized(inMemoryStore) {
                    for (m in inMemoryStore) {
                        arr.put(toJson(m))
                    }
                }
                memoryFile.writeText(arr.toString())
            } catch (e: Exception) {
                Log.w(TAG, "Error saving memories to disk: ${e.message}")
            }
        }
    }

    override suspend fun saveMemory(memory: MemoryItem): Result<MemoryItem> = withContext(Dispatchers.IO) {
        synchronized(inMemoryStore) {
            val idx = inMemoryStore.indexOfFirst { it.id == memory.id }
            if (idx >= 0) {
                inMemoryStore[idx] = memory
            } else {
                inMemoryStore.add(0, memory)
            }
        }
        saveToDisk()

        // Push to Supabase if authenticated
        pushToSupabase(memory)
        Result.success(memory)
    }

    override suspend fun getMemory(id: String): MemoryItem? = withContext(Dispatchers.IO) {
        synchronized(inMemoryStore) {
            inMemoryStore.find { it.id == id && !it.isDeleted }
        }
    }

    override suspend fun listMemories(
        userId: String,
        projectId: String?,
        includeDeleted: Boolean
    ): List<MemoryItem> = withContext(Dispatchers.IO) {
        synchronized(inMemoryStore) {
            inMemoryStore.filter { mem ->
                (includeDeleted || !mem.isDeleted) &&
                        (projectId == null || mem.projectId == projectId)
            }
        }
    }

    override suspend fun searchMemories(
        query: String,
        userId: String,
        projectId: String?
    ): List<MemoryItem> = withContext(Dispatchers.IO) {
        val qTokens = query.lowercase().split(Regex("[^a-zA-Z0-9]+")).filter { it.length > 2 }
        synchronized(inMemoryStore) {
            inMemoryStore.filter { mem ->
                !mem.isDeleted &&
                        (projectId == null || mem.projectId == projectId) &&
                        (qTokens.isEmpty() || qTokens.any { mem.content.lowercase().contains(it) })
            }
        }
    }

    override suspend fun deleteMemory(id: String): Boolean = withContext(Dispatchers.IO) {
        var found = false
        synchronized(inMemoryStore) {
            val idx = inMemoryStore.indexOfFirst { it.id == id }
            if (idx >= 0) {
                inMemoryStore[idx] = inMemoryStore[idx].copy(isDeleted = true, updatedAt = System.currentTimeMillis())
                found = true
            }
        }
        if (found) {
            saveToDisk()
            deleteFromSupabase(id)
        }
        found
    }

    override suspend fun deleteMemoriesByProject(projectId: String, userId: String): Int = withContext(Dispatchers.IO) {
        var count = 0
        synchronized(inMemoryStore) {
            for (i in inMemoryStore.indices) {
                if (inMemoryStore[i].projectId == projectId) {
                    inMemoryStore[i] = inMemoryStore[i].copy(isDeleted = true, updatedAt = System.currentTimeMillis())
                    count++
                }
            }
        }
        if (count > 0) saveToDisk()
        count
    }

    override suspend fun clearAll(userId: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(inMemoryStore) {
            for (i in inMemoryStore.indices) {
                inMemoryStore[i] = inMemoryStore[i].copy(isDeleted = true, updatedAt = System.currentTimeMillis())
            }
        }
        saveToDisk()
        true
    }

    private fun getAuthHeader(user: com.alone.auth.SupabaseUser, auth: SupabaseAuthManager): String {
        val token = user.accessToken
        return if (!token.isNullOrBlank() && token.startsWith("ey") && token.count { it == '.' } == 2) {
            "Bearer $token"
        } else {
            "Bearer ${auth.anonKey}"
        }
    }

    override suspend fun syncWithSupabase(): Int = withContext(Dispatchers.IO) {
        val auth = authManager ?: return@withContext 0
        val user = auth.getCurrentUser() ?: return@withContext 0
        if (user.id.isBlank()) return@withContext 0

        try {
            // Pull remote memories
            val url = "${auth.supabaseUrl}/rest/v1/memories?user_id=eq.${user.id}&is_deleted=eq.false"
            val authHeader = getAuthHeader(user, auth)
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", auth.anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Accept", "application/json")
                .get()
                .build()

            var count = 0
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: "[]"
                    val arr = JSONArray(body)
                    synchronized(inMemoryStore) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val remote = fromJson(obj)
                            val localIdx = inMemoryStore.indexOfFirst { it.id == remote.id }
                            if (localIdx >= 0) {
                                if (remote.updatedAt > inMemoryStore[localIdx].updatedAt) {
                                    inMemoryStore[localIdx] = remote
                                    count++
                                }
                            } else {
                                inMemoryStore.add(0, remote)
                                count++
                            }
                        }
                    }
                    if (count > 0) saveToDisk()
                }
            }
            count
        } catch (e: Exception) {
            Log.w(TAG, "Supabase memory sync notice: ${e.message}")
            0
        }
    }

    private fun pushToSupabase(memory: MemoryItem) {
        val auth = authManager ?: return
        val user = auth.getCurrentUser() ?: return
        if (user.id.isBlank()) return

        try {
            val obj = toJson(memory).apply {
                put("user_id", user.id)
            }
            val url = "${auth.supabaseUrl}/rest/v1/memories"
            val authHeader = getAuthHeader(user, auth)
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", auth.anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(obj.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).execute().close()
        } catch (e: Exception) {
            Log.w(TAG, "Error pushing memory to Supabase: ${e.message}")
        }
    }

    private fun deleteFromSupabase(id: String) {
        val auth = authManager ?: return
        val user = auth.getCurrentUser() ?: return
        if (user.id.isBlank()) return

        try {
            val url = "${auth.supabaseUrl}/rest/v1/memories?id=eq.$id&user_id=eq.${user.id}"
            val authHeader = getAuthHeader(user, auth)
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", auth.anonKey)
                .addHeader("Authorization", authHeader)
                .delete()
                .build()

            httpClient.newCall(request).execute().close()
        } catch (e: Exception) {
            Log.w(TAG, "Error deleting memory from Supabase: ${e.message}")
        }
    }

    private fun toJson(m: MemoryItem): JSONObject {
        return JSONObject().apply {
            put("id", m.id)
            put("user_id", m.userId)
            put("type", m.type.name)
            put("level", m.level.name)
            put("content", m.content)
            put("source_message_id", m.sourceMessageId)
            put("source_conversation_id", m.sourceConversationId)
            put("project_id", m.projectId)
            put("importance", m.importance.toDouble())
            put("confidence", m.confidence.toDouble())
            put("created_at", m.createdAt)
            put("updated_at", m.updatedAt)
            put("last_accessed_at", m.lastAccessedAt)
            put("is_user_created", m.isUserCreated)
            put("is_user_editable", m.isUserEditable)
            put("is_deleted", m.isDeleted)
            put("structured_data", JSONObject(m.structuredData).toString())
        }
    }

    private fun fromJson(obj: JSONObject): MemoryItem {
        val typeStr = obj.optString("type", "FACT")
        val levelStr = obj.optString("level", "SEMANTIC")
        val type = try { MemoryType.valueOf(typeStr) } catch (_: Exception) { MemoryType.FACT }
        val level = try { MemoryLevel.valueOf(levelStr) } catch (_: Exception) { MemoryLevel.SEMANTIC }

        val structMap = mutableMapOf<String, Any?>()
        if (obj.has("structured_data") && !obj.isNull("structured_data")) {
            try {
                val rawStruct = obj.getString("structured_data")
                val sObj = JSONObject(rawStruct)
                for (k in sObj.keys()) {
                    structMap[k] = sObj.get(k)
                }
            } catch (_: Exception) {}
        }

        return MemoryItem(
            id = obj.getString("id"),
            userId = obj.optString("user_id", "local_user"),
            type = type,
            level = level,
            content = obj.getString("content"),
            structuredData = structMap,
            sourceMessageId = if (obj.has("source_message_id") && !obj.isNull("source_message_id")) obj.getString("source_message_id") else null,
            sourceConversationId = if (obj.has("source_conversation_id") && !obj.isNull("source_conversation_id")) obj.getString("source_conversation_id") else null,
            projectId = if (obj.has("project_id") && !obj.isNull("project_id")) obj.getString("project_id") else null,
            importance = obj.optDouble("importance", 0.5).toFloat(),
            confidence = obj.optDouble("confidence", 1.0).toFloat(),
            createdAt = obj.optLong("created_at", System.currentTimeMillis()),
            updatedAt = obj.optLong("updated_at", System.currentTimeMillis()),
            lastAccessedAt = obj.optLong("last_accessed_at", System.currentTimeMillis()),
            isUserCreated = obj.optBoolean("is_user_created", false),
            isUserEditable = obj.optBoolean("is_user_editable", true),
            isDeleted = obj.optBoolean("is_deleted", false)
        )
    }
}
