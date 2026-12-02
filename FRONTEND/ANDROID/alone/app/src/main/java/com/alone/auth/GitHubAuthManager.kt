package com.alone.auth

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Dedicated GitHub Authentication Manager for ALONE.
 *
 * Uses Supabase Auth as the identity provider (OAuth flow with alone://auth/callback).
 * Pure authentication only: does NOT request repository permissions, install GitHub Apps,
 * or perform autonomous coding operations.
 */
class GitHubAuthManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "GitHubAuthManager"
        const val DEFAULT_REDIRECT_URI = "alone://auth/callback"

        @Volatile
        private var instance: GitHubAuthManager? = null

        fun getInstance(context: Context): GitHubAuthManager {
            return instance ?: synchronized(this) {
                instance ?: GitHubAuthManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val supabaseAuth = SupabaseAuthManager.getInstance(context)

    private val _isAuthenticating = MutableStateFlow(false)
    val isAuthenticating: StateFlow<Boolean> = _isAuthenticating.asStateFlow()

    val currentUserState: StateFlow<SupabaseUser?> = supabaseAuth.currentUserState

    /**
     * Builds the Supabase GitHub OAuth authorization URL.
     * When opened in CustomTabs/browser, GitHub prompts the user to sign in
     * and redirects back to alone://auth/callback with the auth code or tokens.
     */
    fun getAuthorizationUrl(redirectUri: String = DEFAULT_REDIRECT_URI): String {
        return supabaseAuth.getGithubAuthUrl(redirectUri)
    }

    suspend fun getLinkAuthorizationUrl(redirectUri: String = DEFAULT_REDIRECT_URI): Result<String> {
        return supabaseAuth.getLinkGithubUrl(redirectUri)
    }

    /**
     * Handles the deep link return from Supabase GitHub OAuth (alone://auth/callback).
     * Parses the authorization code or access/refresh tokens and establishes the Supabase session.
     */
    suspend fun handleOAuthCallback(uri: Uri): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        _isAuthenticating.value = true
        try {
            Log.d(TAG, "Processing GitHub OAuth callback: ${uri.scheme}://${uri.host}${uri.path}")
            val result = supabaseAuth.handleOAuthCallback(uri)
            if (result.isSuccess) {
                val user = result.getOrNull()
                Log.d(TAG, "GitHub OAuth sign-in successful for user: ${user?.email} (${user?.fullName})")
                val pToken = supabaseAuth.getGithubProviderToken()
                    ?: uri.getQueryParameter("provider_token")
                    ?: uri.fragment?.split("&")
                        ?.firstOrNull { it.startsWith("provider_token=") }
                        ?.substringAfter("provider_token=")
                if (!pToken.isNullOrBlank()) {
                    Log.d(TAG, "Syncing GitHub provider_token & repositories to Supabase...")
                    com.alone.integrations.github.GitHubAuthorizationManager
                        .getInstance(context)
                        .connectWithToken(pToken)
                }
            } else {
                Log.e(TAG, "GitHub OAuth sign-in failed: ${result.exceptionOrNull()?.message}")
            }
            result
        } finally {
            _isAuthenticating.value = false
        }
    }

    /**
     * Authenticates with GitHub user profile details via Supabase session.
     */
    suspend fun signInWithAccount(
        username: String,
        email: String? = null,
        avatarUrl: String? = null,
        githubId: String = ""
    ): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        _isAuthenticating.value = true
        try {
            supabaseAuth.signInWithGithubAccount(
                username = username,
                email = email ?: "",
                githubId = githubId,
                avatarUrl = avatarUrl
            )
        } finally {
            _isAuthenticating.value = false
        }
    }

    /**
     * Authenticates with a personal access token for development verification.
     */
    suspend fun signInWithToken(token: String): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        _isAuthenticating.value = true
        try {
            supabaseAuth.signInWithGithubToken(token)
        } finally {
            _isAuthenticating.value = false
        }
    }

    /**
     * Checks if user is authenticated with a valid session.
     */
    fun isLoggedIn(): Boolean = supabaseAuth.isLoggedIn()

    /**
     * Returns currently authenticated user details.
     */
    fun getCurrentUser(): SupabaseUser? = supabaseAuth.getCurrentUser()

    /**
     * Signs out from the current Supabase session.
     */
    fun signOut() {
        supabaseAuth.signOut()
    }
}

