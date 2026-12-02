package com.alone.chat

import android.content.Context
import android.util.Log
import com.alone.auth.SupabaseAuthManager
import com.alone.auth.SupabaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Enterprise sync bridge between ALONE local ConversationManager and Supabase cloud database.
 * Syncs conversations and messages per user into Supabase PostgreSQL tables.
 */
class SupabaseChatSync(private val context: Context) {

    companion object {
        private const val TAG = "SupabaseChatSync"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        @Volatile
        private var instance: SupabaseChatSync? = null

        fun getInstance(context: Context): SupabaseChatSync {
            return instance ?: synchronized(this) {
                instance ?: SupabaseChatSync(context.applicationContext).also { instance = it }
            }
        }
    }

    private val authManager: SupabaseAuthManager = SupabaseAuthManager.getInstance(context)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private fun getAuthHeader(user: SupabaseUser?): String {
        val token = user?.accessToken
        return if (!token.isNullOrBlank() && token.startsWith("ey") && token.count { it == '.' } == 2) {
            "Bearer $token"
        } else {
            "Bearer ${authManager.anonKey}"
        }
    }

    private fun formatIsoDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(epochMillis))
    }

    private fun parseIsoDate(isoStr: String?): Long {
        if (isoStr.isNullOrBlank()) return System.currentTimeMillis()
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse(isoStr.take(19))?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    /**
     * Pushes a full conversation and its messages to Supabase.
     */
    suspend fun pushConversation(convo: ChatConversation): Result<Unit> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not authenticated"))
        if (user.id.isBlank()) {
            return@withContext Result.success(Unit)
        }

        try {
            // 1. Upsert Conversation Header
            val convoObj = JSONObject().apply {
                put("id", convo.id)
                put("user_id", user.id)
                put("title", convo.title)
                if (!convo.summary.isNullOrBlank()) {
                    put("summary", convo.summary)
                }
                put("updated_at", formatIsoDate(convo.updatedAt))
            }

            val convoUrl = "${authManager.supabaseUrl}/rest/v1/conversations"
            val authHeader = getAuthHeader(user)
            val convoRequest = Request.Builder()
                .url(convoUrl)
                .addHeader("apikey", authManager.anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(convoObj.toString().toRequestBody(JSON_MEDIA))
                .build()

            val convoSuccess = httpClient.newCall(convoRequest).execute().use { response ->
                if (!response.isSuccessful && response.code != 409) {
                    val err = response.body?.string() ?: ""
                    Log.w(TAG, "Convo upsert error ${response.code}: $err")
                    false
                } else {
                    true
                }
            }

            if (!convoSuccess) {
                return@withContext Result.failure(Exception("Failed to upsert conversation header"))
            }

            // 2. Upsert Messages
            if (convo.messages.isNotEmpty()) {
                val msgArray = JSONArray()
                for (m in convo.messages) {
                    if (m.status == MessageStatus.STREAMING) continue
                    msgArray.put(JSONObject().apply {
                        put("id", m.id)
                        put("conversation_id", convo.id)
                        put("user_id", user.id)
                        put("role", m.role.name)
                        put("content", m.content)
                        put("status", m.status.name)
                        put("timestamp", m.timestamp)
                        if (!m.model.isNullOrBlank()) {
                            put("model", m.model)
                        }
                    })
                }

                if (msgArray.length() > 0) {
                    val msgUrl = "${authManager.supabaseUrl}/rest/v1/messages"
                    val msgRequest = Request.Builder()
                        .url(msgUrl)
                        .addHeader("apikey", authManager.anonKey)
                        .addHeader("Authorization", authHeader)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "resolution=merge-duplicates")
                        .post(msgArray.toString().toRequestBody(JSON_MEDIA))
                        .build()

                    httpClient.newCall(msgRequest).execute().use { response ->
                        if (!response.isSuccessful && response.code != 409) {
                            val err = response.body?.string() ?: ""
                            Log.w(TAG, "Messages upsert error ${response.code}: $err")
                        }
                    }
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "Push conversation exception: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Pushes a single chat message directly to Supabase in real-time.
     */
    suspend fun pushMessage(message: ChatMessage): Result<Unit> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not authenticated"))
        if (user.id.isBlank()) {
            return@withContext Result.success(Unit)
        }
        if (message.status == MessageStatus.STREAMING) {
            return@withContext Result.success(Unit)
        }

        try {
            val msgObj = JSONObject().apply {
                put("id", message.id)
                put("conversation_id", message.conversationId)
                put("user_id", user.id)
                put("role", message.role.name)
                put("content", message.content)
                put("status", message.status.name)
                put("timestamp", message.timestamp)
                if (!message.model.isNullOrBlank()) {
                    put("model", message.model)
                }
            }

            val msgUrl = "${authManager.supabaseUrl}/rest/v1/messages"
            val authHeader = getAuthHeader(user)
            val msgRequest = Request.Builder()
                .url(msgUrl)
                .addHeader("apikey", authManager.anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(msgObj.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(msgRequest).execute().use { response ->
                if (response.isSuccessful || response.code == 409) {
                    Result.success(Unit)
                } else {
                    val err = response.body?.string() ?: ""
                    Log.w(TAG, "Message sync error ${response.code}: $err")
                    Result.failure(Exception("Message sync error ${response.code}: $err"))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Push message exception: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Fetches all remote conversations and their messages from Supabase for this user.
     */
    suspend fun pullRemoteConversations(): Result<List<ChatConversation>> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not authenticated"))
        if (user.id.isBlank()) {
            return@withContext Result.success(emptyList())
        }

        try {
            val convoUrl = "${authManager.supabaseUrl}/rest/v1/conversations?user_id=eq.${user.id}&order=updated_at.desc"
            val authHeader = getAuthHeader(user)
            val request = Request.Builder()
                .url(convoUrl)
                .addHeader("apikey", authManager.anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Accept", "application/json")
                .get()
                .build()

            val remoteConversations = mutableListOf<ChatConversation>()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
                }

                val body = response.body?.string() ?: "[]"
                val jsonArr = JSONArray(body)

                for (i in 0 until jsonArr.length()) {
                    val obj = jsonArr.getJSONObject(i)
                    val id = obj.getString("id")
                    val title = obj.optString("title", "Chat")
                    val summary = if (obj.has("summary") && !obj.isNull("summary")) obj.getString("summary") else null
                    val updatedAt = parseIsoDate(obj.optString("updated_at", ""))
                    val createdAt = parseIsoDate(obj.optString("created_at", ""))

                    // Fetch messages for this conversation
                    val messages = fetchMessagesForConversation(id, user)

                    remoteConversations.add(
                        ChatConversation(
                            id = id,
                            title = title,
                            createdAt = createdAt,
                            updatedAt = updatedAt,
                            summary = summary,
                            messages = messages
                        )
                    )
                }
            }

            Result.success(remoteConversations)
        } catch (e: Exception) {
            Log.w(TAG, "Pull remote conversations notice: ${e.message}")
            Result.failure(e)
        }
    }

    private fun fetchMessagesForConversation(convoId: String, user: SupabaseUser): List<ChatMessage> {
        try {
            val msgUrl = "${authManager.supabaseUrl}/rest/v1/messages?conversation_id=eq.$convoId&order=timestamp.asc"
            val authHeader = getAuthHeader(user)
            val request = Request.Builder()
                .url(msgUrl)
                .addHeader("apikey", authManager.anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Accept", "application/json")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: "[]"
                val arr = JSONArray(body)
                val list = mutableListOf<ChatMessage>()
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val roleStr = m.optString("role", "USER")
                    val role = try { MessageRole.valueOf(roleStr) } catch (_: Exception) { MessageRole.USER }
                    val statusStr = m.optString("status", "SUCCESS")
                    val status = try { MessageStatus.valueOf(statusStr) } catch (_: Exception) { MessageStatus.SUCCESS }
                    val modelName = if (m.has("model") && !m.isNull("model")) m.getString("model") else null

                    list.add(
                        ChatMessage(
                            id = m.getString("id"),
                            conversationId = convoId,
                            role = role,
                            content = m.optString("content", ""),
                            status = status,
                            timestamp = m.optLong("timestamp", System.currentTimeMillis()),
                            model = modelName
                        )
                    )
                }
                return list
            }
        } catch (_: Exception) {
            return emptyList()
        }
    }

    /**
     * Deletes a conversation from Supabase cloud database.
     */
    suspend fun deleteRemoteConversation(convoId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not authenticated"))
        if (user.id.isBlank()) {
            return@withContext Result.success(Unit)
        }

        try {
            val targetUrl = "${authManager.supabaseUrl}/rest/v1/conversations?id=eq.$convoId&user_id=eq.${user.id}"
            val authHeader = getAuthHeader(user)
            val request = Request.Builder()
                .url(targetUrl)
                .addHeader("apikey", authManager.anonKey)
                .addHeader("Authorization", authHeader)
                .delete()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Delete failed with code ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Pushes a structured memory item to Supabase cloud.
     */
    suspend fun pushMemory(
        id: String,
        type: String,
        content: String,
        importance: Float = 0.5f,
        isUserCreated: Boolean = false,
        structuredData: String = "{}"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not authenticated"))
        if (user.id.isBlank()) {
            return@withContext Result.success(Unit)
        }

        try {
            val memObj = JSONObject().apply {
                put("id", id)
                put("user_id", user.id)
                put("type", type)
                put("content", content)
                put("importance", importance.toDouble())
                put("is_user_created", isUserCreated)
                put("structured_data", structuredData)
                put("updated_at", System.currentTimeMillis())
            }

            val targetUrl = "${authManager.supabaseUrl}/rest/v1/memories"
            val authHeader = getAuthHeader(user)
            val request = Request.Builder()
                .url(targetUrl)
                .addHeader("apikey", authManager.anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(memObj.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 409) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Memory sync error ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Deletes a memory item from Supabase cloud.
     */
    suspend fun deleteRemoteMemory(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("Not authenticated"))
        if (user.id.isBlank()) {
            return@withContext Result.success(Unit)
        }

        try {
            val targetUrl = "${authManager.supabaseUrl}/rest/v1/memories?id=eq.$id&user_id=eq.${user.id}"
            val authHeader = getAuthHeader(user)
            val request = Request.Builder()
                .url(targetUrl)
                .addHeader("apikey", authManager.anonKey)
                .addHeader("Authorization", authHeader)
                .delete()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Memory delete error ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
