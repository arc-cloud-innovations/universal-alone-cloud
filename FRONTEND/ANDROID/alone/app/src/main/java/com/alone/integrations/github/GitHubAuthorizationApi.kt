package com.alone.integrations.github

import android.content.Context
import android.util.Log
import com.alone.auth.SupabaseAuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class GitHubAuthorizationApi(private val context: Context) {

    companion object {
        private const val TAG = "GitHubAuthApi"
        // Production Vercel Backend
        const val DEFAULT_BACKEND_URL = "https://aloneengine.vercel.app"
    }

    private val authManager = SupabaseAuthManager.getInstance(context)

    /**
     * Calls POST /integrations/github/authorization/start
     * Returns the official GitHub App installation URL with cryptographically secure state.
     */
    suspend fun startAuthorization(
        expectedGithubId: Long? = null,
        expectedLogin: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val uid = authManager.currentUserState.value?.id
            val endpoint = if (!uid.isNullOrBlank()) {
                "$DEFAULT_BACKEND_URL/integrations/github/authorization/start?user_id=$uid"
            } else {
                "$DEFAULT_BACKEND_URL/integrations/github/authorization/start"
            }
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (!uid.isNullOrBlank()) {
                    setRequestProperty("X-User-ID", uid)
                }
                val ghToken = authManager.getGithubProviderToken()
                if (!ghToken.isNullOrBlank()) {
                    setRequestProperty("X-GitHub-Token", ghToken)
                }
                connectTimeout = 15000
                readTimeout = 15000
            }

            val body = JSONObject().apply {
                if (expectedGithubId != null) put("expected_github_id", expectedGithubId)
                if (expectedLogin != null) put("expected_login", expectedLogin)
                if (!uid.isNullOrBlank()) put("user_id", uid)
                put("redirect_uri", "alone://auth/callback")
            }

            conn.outputStream.use { os ->
                os.write(body.toString().toByteArray())
                os.flush()
            }

            val code = conn.responseCode
            val responseStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respStr = BufferedReader(InputStreamReader(responseStream)).readText()

            if (code in 200..299) {
                val json = JSONObject(respStr)
                val installUrl = json.getString("install_url")
                Result.success(installUrl)
            } else {
                Log.e(TAG, "startAuthorization failed: $code - $respStr")
                Result.failure(Exception("Failed to generate authorization URL ($code): $respStr"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "startAuthorization error", e)
            Result.failure(e)
        }
    }

    /**
     * Calls GET /integrations/github/authorization/status
     */
    suspend fun getStatus(explicitUid: String? = null): Result<GitHubAuthorizationStatus> = withContext(Dispatchers.IO) {
        try {
            val uid = explicitUid ?: authManager.currentUserState.value?.id
            val endpoint = if (!uid.isNullOrBlank()) {
                "$DEFAULT_BACKEND_URL/integrations/github/authorization/status?user_id=$uid"
            } else {
                "$DEFAULT_BACKEND_URL/integrations/github/authorization/status"
            }
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (!uid.isNullOrBlank()) {
                    setRequestProperty("X-User-ID", uid)
                }
                connectTimeout = 15000
                readTimeout = 15000
            }

            val code = conn.responseCode
            val responseStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respStr = BufferedReader(InputStreamReader(responseStream)).readText()

            if (code in 200..299) {
                val json = JSONObject(respStr)
                val instArray = json.optJSONArray("installations")
                val instList = mutableListOf<GitHubInstallation>()
                if (instArray != null) {
                    for (i in 0 until instArray.length()) {
                        val obj = instArray.optJSONObject(i)
                        if (obj != null) {
                            instList.add(GitHubInstallation.fromJson(obj))
                        }
                    }
                }

                val userProfile = json.optJSONObject("user_profile")?.let {
                    GitHubUserProfile.fromJson(it)
                }

                val status = GitHubAuthorizationStatus(
                    isAuthenticated = json.optBoolean("is_authenticated", true),
                    userId = json.optString("user_id", uid),
                    hasInstallation = json.optBoolean("has_installation", false),
                    installations = instList,
                    totalRepositories = json.optInt("total_repositories", 0),
                    userProfile = userProfile
                )
                Result.success(status)
            } else {
                Result.failure(Exception("HTTP $code: $respStr"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "getStatus error", e)
            Result.failure(e)
        }
    }

    /**
     * Calls POST /integrations/github/installations/{installation_id}/repositories/refresh
     */
    suspend fun refreshRepositories(installationId: Long): Result<List<GitHubRepository>> = withContext(Dispatchers.IO) {
        try {
            val uid = authManager.currentUserState.value?.id
            val endpoint = if (!uid.isNullOrBlank()) {
                "$DEFAULT_BACKEND_URL/integrations/github/installations/$installationId/repositories/refresh?user_id=$uid"
            } else {
                "$DEFAULT_BACKEND_URL/integrations/github/installations/$installationId/repositories/refresh"
            }
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (!uid.isNullOrBlank()) {
                    setRequestProperty("X-User-ID", uid)
                }
                val ghToken = authManager.getGithubProviderToken()
                if (!ghToken.isNullOrBlank()) {
                    setRequestProperty("X-GitHub-Token", ghToken)
                }
                connectTimeout = 15000
                readTimeout = 15000
            }

            val code = conn.responseCode
            val responseStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respStr = BufferedReader(InputStreamReader(responseStream)).readText()

            if (code in 200..299) {
                val json = JSONObject(respStr)
                val arr = json.optJSONArray("repositories")
                val list = mutableListOf<GitHubRepository>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i)
                        if (obj != null) {
                            list.add(GitHubRepository.fromJson(obj))
                        }
                    }
                }
                Result.success(list)
            } else {
                Result.failure(Exception("HTTP $code: $respStr"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "refreshRepositories error", e)
            Result.failure(e)
        }
    }

    /**
     * Calls POST /integrations/github/authorization/revoke?installation_id={id}
     */
    suspend fun revokeAuthorization(installationId: Long): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val uid = authManager.currentUserState.value?.id
            val endpoint = if (!uid.isNullOrBlank()) {
                "$DEFAULT_BACKEND_URL/integrations/github/authorization/revoke?installation_id=$installationId&user_id=$uid"
            } else {
                "$DEFAULT_BACKEND_URL/integrations/github/authorization/revoke?installation_id=$installationId"
            }
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (!uid.isNullOrBlank()) {
                    setRequestProperty("X-User-ID", uid)
                }
                connectTimeout = 15000
                readTimeout = 15000
            }

            val code = conn.responseCode
            if (code in 200..299) {
                Result.success(true)
            } else {
                Result.failure(Exception("HTTP $code"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "revokeAuthorization error", e)
            Result.failure(e)
        }
    }

    /**
     * Calls DELETE /integrations/github/repositories/{repo_id}
     */
    suspend fun removeRepository(repoId: Long): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val uid = authManager.currentUserState.value?.id
            val endpoint = if (!uid.isNullOrBlank()) {
                "$DEFAULT_BACKEND_URL/integrations/github/repositories/$repoId?user_id=$uid"
            } else {
                "$DEFAULT_BACKEND_URL/integrations/github/repositories/$repoId"
            }
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (!uid.isNullOrBlank()) {
                    setRequestProperty("X-User-ID", uid)
                }
                connectTimeout = 15000
                readTimeout = 15000
            }

            val code = conn.responseCode
            if (code in 200..299) {
                Result.success(true)
            } else {
                Result.failure(Exception("HTTP $code"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "removeRepository error", e)
            Result.failure(e)
        }
    }

    /**
     * Calls POST /integrations/github/account/delete
     * Permanently deletes total account and all data bound to the user's UID.
     */
    suspend fun deleteAccount(confirmationUsername: String, explicitUid: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val uid = explicitUid ?: authManager.currentUserState.value?.id
            val endpoint = if (!uid.isNullOrBlank()) {
                "$DEFAULT_BACKEND_URL/integrations/github/account/delete?user_id=$uid"
            } else {
                "$DEFAULT_BACKEND_URL/integrations/github/account/delete"
            }
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (!uid.isNullOrBlank()) {
                    setRequestProperty("X-User-ID", uid)
                }
                connectTimeout = 15000
                readTimeout = 15000
            }

            val body = JSONObject().apply {
                put("confirmation_username", confirmationUsername)
            }

            conn.outputStream.use { os ->
                os.write(body.toString().toByteArray())
                os.flush()
            }

            val code = conn.responseCode
            val responseStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respStr = BufferedReader(InputStreamReader(responseStream)).readText()

            if (code in 200..299) {
                Result.success(true)
            } else {
                Log.e(TAG, "deleteAccount failed: $code - $respStr")
                Result.failure(Exception("Failed to delete account ($code): $respStr"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "deleteAccount error", e)
            Result.failure(e)
        }
    }

    /**
     * Synchronizes user profile and authorized repositories into Supabase RAG storage for UID.
     */
    suspend fun syncUserRAG(explicitUid: String? = null): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val uid = explicitUid ?: authManager.currentUserState.value?.id
            if (uid.isNullOrBlank()) {
                return@withContext Result.failure(Exception("No user UID available"))
            }
            val endpoint = "$DEFAULT_BACKEND_URL/integrations/github/rag/user/sync?user_id=$uid"
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                setRequestProperty("X-User-ID", uid)
                connectTimeout = 15000
                readTimeout = 15000
            }

            conn.outputStream.use { os ->
                os.write("{}".toByteArray())
                os.flush()
            }

            val code = conn.responseCode
            val responseStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respStr = BufferedReader(InputStreamReader(responseStream)).readText()

            if (code in 200..299) {
                Result.success(JSONObject(respStr))
            } else {
                Log.e(TAG, "syncUserRAG failed: $code - $respStr")
                Result.failure(Exception("RAG Sync failed ($code): $respStr"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncUserRAG error", e)
            Result.failure(e)
        }
    }

    /**
     * Searches user RAG memories using semantic vector distance in Supabase.
     */
    suspend fun searchUserRAG(query: String, explicitUid: String? = null, topK: Int = 5): Result<List<UserRAGMemoryItem>> = withContext(Dispatchers.IO) {
        try {
            val uid = explicitUid ?: authManager.currentUserState.value?.id
            if (uid.isNullOrBlank()) {
                return@withContext Result.failure(Exception("No user UID available"))
            }
            val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
            val endpoint = "$DEFAULT_BACKEND_URL/integrations/github/rag/user/search?query=$encodedQuery&top_k=$topK&user_id=$uid"
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Content-Type", "application/json")
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                setRequestProperty("X-User-ID", uid)
                connectTimeout = 15000
                readTimeout = 15000
            }

            val code = conn.responseCode
            val responseStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respStr = BufferedReader(InputStreamReader(responseStream)).readText()

            if (code in 200..299) {
                val json = JSONObject(respStr)
                val arr = json.optJSONArray("memories") ?: org.json.JSONArray()
                val list = mutableListOf<UserRAGMemoryItem>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i)
                    if (item != null) {
                        list.add(UserRAGMemoryItem.fromJson(item))
                    }
                }
                Result.success(list)
            } else {
                Log.e(TAG, "searchUserRAG failed: $code - $respStr")
                Result.failure(Exception("RAG Search failed ($code): $respStr"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "searchUserRAG error", e)
            Result.failure(e)
        }
    }

    /**
     * Calls POST /integrations/github/auth/sync-token
     * Persists the authenticated user's live GitHub OAuth token on the backend bound to their UID.
     */
    suspend fun syncGithubToken(githubToken: String, explicitUid: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val uid = explicitUid ?: authManager.currentUserState.value?.id
            if (uid.isNullOrBlank() || githubToken.isBlank()) {
                return@withContext Result.failure(Exception("Missing UID or GitHub token"))
            }
            val endpoint = "$DEFAULT_BACKEND_URL/integrations/github/auth/sync-token?user_id=$uid"
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                setRequestProperty("X-User-ID", uid)
                setRequestProperty("X-GitHub-Token", githubToken)
                connectTimeout = 15000
                readTimeout = 15000
            }

            val body = JSONObject().apply {
                put("github_token", githubToken)
                put("user_id", uid)
            }

            conn.outputStream.use { os ->
                os.write(body.toString().toByteArray())
                os.flush()
            }

            val code = conn.responseCode
            if (code in 200..299) {
                Result.success(true)
            } else {
                val respStr = BufferedReader(InputStreamReader(conn.errorStream ?: conn.inputStream)).readText()
                Log.w(TAG, "syncGithubToken failed: $code - $respStr")
                Result.failure(Exception("HTTP $code: $respStr"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncGithubToken error", e)
            Result.failure(e)
        }
    }

    /**
     * Ingests custom user knowledge chunk into Supabase RAG storage bound to UID.
     */
    suspend fun ingestUserRAG(
        title: String,
        content: String,
        category: String = "USER_DATA",
        explicitUid: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val uid = explicitUid ?: authManager.currentUserState.value?.id
            if (uid.isNullOrBlank()) {
                return@withContext Result.failure(Exception("No user UID available"))
            }
            val endpoint = "$DEFAULT_BACKEND_URL/integrations/github/rag/user/ingest?user_id=$uid"
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                val token = authManager.currentUserState.value?.accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                setRequestProperty("X-User-ID", uid)
                connectTimeout = 15000
                readTimeout = 15000
            }

            val body = JSONObject().apply {
                put("title", title)
                put("content", content)
                put("category", category)
                put("user_id", uid)
            }

            conn.outputStream.use { os ->
                os.write(body.toString().toByteArray())
                os.flush()
            }

            val code = conn.responseCode
            val responseStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respStr = BufferedReader(InputStreamReader(responseStream)).readText()

            if (code in 200..299) {
                Result.success(true)
            } else {
                Log.e(TAG, "ingestUserRAG failed: $code - $respStr")
                Result.failure(Exception("RAG Ingest failed ($code): $respStr"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "ingestUserRAG error", e)
            Result.failure(e)
        }
    }
}
