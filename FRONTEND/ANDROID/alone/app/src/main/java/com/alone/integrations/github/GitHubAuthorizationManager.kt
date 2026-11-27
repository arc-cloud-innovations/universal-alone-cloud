package com.alone.integrations.github

import kotlinx.coroutines.launch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.alone.auth.SupabaseAuthManager
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class GitHubAuthorizationManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "GitHubAuthManager1.0"

        @Volatile
        private var instance: GitHubAuthorizationManager? = null

        fun getInstance(context: Context): GitHubAuthorizationManager {
            return instance ?: synchronized(this) {
                instance ?: GitHubAuthorizationManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val api = GitHubAuthorizationApi(context)
    private val authManager = SupabaseAuthManager.getInstance(context)

    private val _statusState = MutableStateFlow<GitHubAuthorizationStatus?>(null)
    val statusState: StateFlow<GitHubAuthorizationStatus?> = _statusState.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearStatus() {
        _statusState.value = null
        _isLoading.value = false
        _errorMessage.value = null
    }

    suspend fun refreshStatus(explicitUid: String? = null) {
        val uid = explicitUid ?: authManager.currentUserState.value?.id
        if (uid.isNullOrBlank() || authManager.currentUserState.value?.isGuest == true) {
            _statusState.value = null
            _isLoading.value = false
            return
        }
        _isLoading.value = true
        _errorMessage.value = null
        val res = api.getStatus(uid)
        if (res.isSuccess) {
            val status = res.getOrNull()
            if (status != null && !status.isAuthenticated) {
                _statusState.value = null
            } else {
                _statusState.value = status
            }
        } else {
            _errorMessage.value = res.exceptionOrNull()?.message
            _statusState.value = null
        }
        _isLoading.value = false
    }

    suspend fun startAuthorizationFlow(
        expectedGithubId: Long? = null,
        expectedLogin: String? = null
    ): Result<String> {
        _isLoading.value = true
        _errorMessage.value = null
        val res = api.startAuthorization(expectedGithubId, expectedLogin)
        _isLoading.value = false
        if (res.isFailure) {
            _errorMessage.value = res.exceptionOrNull()?.message
        }
        return res
    }

    suspend fun refreshRepositories(installationId: Long) {
        _isLoading.value = true
        val res = api.refreshRepositories(installationId)
        if (res.isSuccess) {
            refreshStatus()
        } else {
            _errorMessage.value = res.exceptionOrNull()?.message
            _isLoading.value = false
        }
    }

    suspend fun revokeInstallation(installationId: Long): Boolean {
        _isLoading.value = true
        val res = api.revokeAuthorization(installationId)
        val success = res.isSuccess && res.getOrDefault(false)
        if (success) {
            refreshStatus()
        } else {
            _errorMessage.value = res.exceptionOrNull()?.message
            _isLoading.value = false
        }
        return success
    }

    suspend fun removeRepository(repoId: Long): Boolean {
        _isLoading.value = true
        // Optimistically update local status state so repo disappears immediately in UI
        val cur = _statusState.value
        if (cur != null) {
            val updated = cur.installations.map { inst ->
                inst.copy(repositories = inst.repositories.filter { it.id != repoId })
            }
            _statusState.value = cur.copy(
                installations = updated,
                totalRepositories = (cur.totalRepositories - 1).coerceAtLeast(0)
            )
        }
        val res = api.removeRepository(repoId)
        val success = res.isSuccess && res.getOrDefault(false)
        if (!success) {
            refreshStatus()
        }
        _isLoading.value = false
        return success
    }

    suspend fun deleteAccount(confirmationUsername: String, explicitUid: String? = null): Result<Boolean> {
        _isLoading.value = true
        val res = api.deleteAccount(confirmationUsername, explicitUid)
        if (res.isSuccess) {
            _statusState.value = null
        } else {
            _errorMessage.value = res.exceptionOrNull()?.message
        }
        _isLoading.value = false
        return res
    }

    fun handleDeepLinkInstallationCallback(uri: Uri): Boolean {
        val installationIdStr = uri.getQueryParameter("installation_id")
        val error = uri.getQueryParameter("error")
        if (error != null) {
            _errorMessage.value = error
            return false
        }
        if (installationIdStr != null) {
            Log.d(TAG, "Successfully processed installation callback deep link: installation_id=$installationIdStr")
            val instId = installationIdStr.toLongOrNull()
            if (instId != null) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    api.saveInstallationToSupabase(instId)
                    refreshStatus()
                }
            }
            return true
        }
        return false
    }

    /**
     * Persists the authenticated user's live GitHub OAuth provider_token to the backend
     * strictly bound to their UID, and refreshes status.
     */
    suspend fun syncGithubToken(providerToken: String?, explicitUid: String? = null) {
        val uid = explicitUid ?: authManager.currentUserState.value?.id
        if (uid.isNullOrBlank() || providerToken.isNullOrBlank()) return
        api.syncGithubToken(providerToken, uid)
    }

    /**
     * Synchronizes authenticated user data & repositories into Supabase RAG memory.
     */
    suspend fun syncUserRAG(explicitUid: String? = null): Result<JSONObject> {
        val uid = explicitUid ?: authManager.currentUserState.value?.id
        return api.syncUserRAG(uid)
    }

    /**
     * Queries user RAG memories from Supabase pgvector strictly for the current UID.
     */
    suspend fun searchUserRAG(query: String, explicitUid: String? = null, topK: Int = 5): Result<List<UserRAGMemoryItem>> {
        val uid = explicitUid ?: authManager.currentUserState.value?.id
        return api.searchUserRAG(query, uid, topK)
    }

    /**
     * Ingests a new user knowledge or context chunk into Supabase RAG storage bound to UID.
     */
    suspend fun ingestUserRAG(title: String, content: String, category: String = "USER_DATA", explicitUid: String? = null): Result<Boolean> {
        val uid = explicitUid ?: authManager.currentUserState.value?.id
        return api.ingestUserRAG(title, content, category, explicitUid = uid)
    }

    /**
     * Authenticates a separate GitHub account via Personal Access Token, saves it to Supabase
     * `github_connections`, syncs repositories to `github_repositories`, and refreshes status.
     */
    suspend fun connectWithToken(pat: String): Result<Boolean> {
        _isLoading.value = true
        _errorMessage.value = null
        val res = api.connectGitHubWithToken(pat)
        if (res.isSuccess) {
            refreshStatus()
        } else {
            _errorMessage.value = res.exceptionOrNull()?.message ?: "Failed to connect GitHub account"
            _isLoading.value = false
        }
        return res
    }
}
