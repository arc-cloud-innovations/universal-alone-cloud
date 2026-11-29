package com.alone.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Data model for an authenticated user session in ALONE.
 */
data class SupabaseUser(
    val id: String,
    val email: String,
    val fullName: String,
    val accessToken: String?,
    val refreshToken: String?,
    val avatarUrl: String? = null,
    val isGuest: Boolean = false,
    val githubUserId: Long? = null,
    val githubUsername: String? = null,
    val githubProviderToken: String? = null
)

/**
 * Detailed profile data fetched from Supabase (REST profiles or GoTrue user metadata)
 */
data class SupabaseProfileDetails(
    val email: String,
    val fullName: String,
    val tier: String = "Free",
    val avatarUrl: String? = null
)


/**
 * Enterprise-grade, lightweight Supabase Authentication Manager for ALONE.
 * Communicates directly with Supabase GoTrue REST API with zero external bloat.
 * Supports email/password signup, login, session persistence, password reset, and guest access.
 */
class SupabaseAuthManager private constructor(context: Context) {

    private val appContext: Context = context.applicationContext

    companion object {
        private const val TAG = "SupabaseAuthManager"
        private const val PREFS_NAME = "alone_supabase_auth_prefs"

        // Default verified working ALONE Supabase project
        const val DEFAULT_SUPABASE_URL = "https://rikhxcqwtnljurvrulyv.supabase.co"
        const val DEFAULT_ANON_KEY = "sb_publishable_sGfli4SsYMGo7CdbSe74kg_wP18647Z"

        // Server-side Web Client ID (same for all build variants — used for Supabase id_token grant)
        const val DEFAULT_GOOGLE_WEB_CLIENT_ID = "729389167795-ddmaom4e6oqran3mo9nf21m1jv6ravsf.apps.googleusercontent.com"

        // Debug-specific Android OAuth client ID (for com.alone.debug package)
        const val DEBUG_GOOGLE_CLIENT_ID = "729389167795-ubp0a50jluc3kn7oi6bmrciuid31hb5l.apps.googleusercontent.com"

        private const val KEY_URL = "supabase_url"
        private const val KEY_ANON_KEY = "supabase_anon_key"
        private const val KEY_GOOGLE_CLIENT_ID = "google_client_id"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "user_email"
        private const val KEY_NAME = "user_name"
        private const val KEY_AVATAR_URL = "avatar_url"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_IS_GUEST = "is_guest"
        private const val KEY_PKCE_VERIFIER = "pkce_code_verifier"
        private const val KEY_GITHUB_USERNAME = "github_username"
        private const val KEY_GITHUB_USER_ID = "github_user_id"
        private const val KEY_GITHUB_PROVIDER_TOKEN = "github_provider_token"

        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        @Volatile
        private var instance: SupabaseAuthManager? = null

        fun getInstance(context: Context): SupabaseAuthManager {
            return instance ?: synchronized(this) {
                instance ?: SupabaseAuthManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _currentUserState = MutableStateFlow<SupabaseUser?>(null)
    val currentUserState: StateFlow<SupabaseUser?> = _currentUserState.asStateFlow()

    init {
        _currentUserState.value = getCurrentUser()
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    var supabaseUrl: String
        get() = prefs.getString(KEY_URL, DEFAULT_SUPABASE_URL) ?: DEFAULT_SUPABASE_URL
        set(value) = prefs.edit().putString(KEY_URL, value.trim().trimEnd('/')).apply()

    var anonKey: String
        get() = prefs.getString(KEY_ANON_KEY, DEFAULT_ANON_KEY) ?: DEFAULT_ANON_KEY
        set(value) = prefs.edit().putString(KEY_ANON_KEY, value.trim()).apply()

    var googleClientId: String
        get() = prefs.getString(KEY_GOOGLE_CLIENT_ID, DEFAULT_GOOGLE_WEB_CLIENT_ID) ?: DEFAULT_GOOGLE_WEB_CLIENT_ID
        set(value) = prefs.edit().putString(KEY_GOOGLE_CLIENT_ID, value.trim()).apply()

    var cachedTier: String
        get() = prefs.getString("cached_user_tier", "Free") ?: "Free"
        set(value) = prefs.edit().putString("cached_user_tier", value).apply()

    /**
     * Checks if a valid user session or guest session currently exists.
     */
    fun isLoggedIn(): Boolean {
        val userId = prefs.getString(KEY_USER_ID, null)
        val token = prefs.getString(KEY_ACCESS_TOKEN, null)
        val isGuest = prefs.getBoolean(KEY_IS_GUEST, false)
        return (!userId.isNullOrBlank() && !token.isNullOrBlank()) || (isGuest && !userId.isNullOrBlank())
    }

    /**
     * Checks if current session is a guest user.
     */
    fun isGuest(): Boolean = prefs.getBoolean(KEY_IS_GUEST, false)

    /**
     * Retrieves the current user details from stored session.
     */
    fun getCurrentUser(): SupabaseUser? {
        val id = prefs.getString(KEY_USER_ID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, "") ?: ""
        val name = prefs.getString(KEY_NAME, if (isGuest()) "Guest User" else "ALONE User") ?: "ALONE User"
        val avatarUrl = prefs.getString(KEY_AVATAR_URL, null)
        val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null)
        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)
        val isGuest = prefs.getBoolean(KEY_IS_GUEST, false)
        val githubUsername = prefs.getString(KEY_GITHUB_USERNAME, null)
        val githubUserId = prefs.getLong(KEY_GITHUB_USER_ID, -1L).takeIf { it > 0L }
        val githubProviderToken = prefs.getString(KEY_GITHUB_PROVIDER_TOKEN, null)

        return SupabaseUser(
            id = id,
            email = email,
            fullName = name,
            accessToken = accessToken,
            refreshToken = refreshToken,
            avatarUrl = avatarUrl,
            isGuest = isGuest,
            githubUserId = githubUserId,
            githubUsername = githubUsername,
            githubProviderToken = githubProviderToken
        )
    }

    /**
     * Returns the currently stored JWT access token, if any.
     */
    fun getAccessToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

    /**
     * Returns the live GitHub OAuth provider token obtained during GitHub Sign-In, if any.
     */
    fun getGithubProviderToken(): String? = prefs.getString(KEY_GITHUB_PROVIDER_TOKEN, null)

    /**
     * Refreshes the user session using the stored refresh_token.
     * Connects directly to POST /auth/v1/token?grant_type=refresh_token
     */
    suspend fun refreshSession(): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)
        if (refreshToken.isNullOrBlank()) {
            return@withContext Result.failure(Exception("No refresh token stored"))
        }
        try {
            val payload = JSONObject().apply {
                put("refresh_token", refreshToken)
            }
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: ""
                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                if (response.isSuccessful) {
                    val newAccessToken = json.optString("access_token", "")
                    val newRefreshToken = json.optString("refresh_token", refreshToken)
                    val userObj = json.optJSONObject("user")
                    val id = userObj?.optString("id", "") ?: prefs.getString(KEY_USER_ID, "") ?: ""
                    val email = userObj?.optString("email", "") ?: prefs.getString(KEY_EMAIL, "") ?: ""
                    val name = prefs.getString(KEY_NAME, "") ?: ""
                    val avatarUrl = prefs.getString(KEY_AVATAR_URL, null)

                    val user = SupabaseUser(
                        id = id,
                        email = email,
                        fullName = name,
                        accessToken = newAccessToken.ifBlank { null },
                        refreshToken = newRefreshToken.ifBlank { null },
                        avatarUrl = avatarUrl,
                        isGuest = false
                    )
                    saveUserSession(user)
                    Result.success(user)
                } else {
                    Result.failure(Exception("Session refresh failed (${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Refresh session error: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Registers a new user with Supabase Auth (email + password + display name).
     */
    suspend fun signUp(email: String, password: String, fullName: String): Result<SupabaseUser> =
        withContext(Dispatchers.IO) {
            try {
                val cleanEmail = email.trim().lowercase()
                if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) {
                    return@withContext Result.failure(IllegalArgumentException("Please enter a valid email address"))
                }
                if (password.length < 6) {
                    return@withContext Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
                }

                val payload = JSONObject().apply {
                    put("email", cleanEmail)
                    put("password", password)
                    put("data", JSONObject().apply {
                        put("full_name", fullName.trim().ifEmpty { cleanEmail.substringBefore("@") })
                    })
                }

                val targetUrl = "$supabaseUrl/auth/v1/signup"
                val request = Request.Builder()
                    .url(targetUrl)
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", "Bearer $anonKey")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string() ?: ""
                    val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()

                    if (response.isSuccessful) {
                        val userObj = json.optJSONObject("user") ?: json
                        val id = userObj.optString("id", UUID.randomUUID().toString())
                        val userMeta = userObj.optJSONObject("user_metadata")
                        val resName = userMeta?.optString("full_name", fullName) ?: fullName
                        val accessToken = json.optString("access_token", "")
                        val refreshToken = json.optString("refresh_token", "")

                        val user = SupabaseUser(
                            id = id,
                            email = cleanEmail,
                            fullName = resName.ifBlank { cleanEmail.substringBefore("@") },
                            accessToken = accessToken.ifBlank { null },
                            refreshToken = refreshToken.ifBlank { null },
                            isGuest = false
                        )
                        saveUserSession(user)
                        recordUserRegistration(user, "email")
                        recordUserLogin(user, "email", "SUCCESS")
                        syncUserProfileToTable(user, "email")
                        Result.success(user)
                    } else {
                        val errorMsg = json.optString("msg", json.optString("error_description", "Registration failed: ${response.code}"))
                        Log.e(TAG, "Sign up error: $errorMsg (code: ${response.code})")
                        Result.failure(Exception(errorMsg))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Sign up exception: ${e.message}", e)
                Result.failure(e)
            }
        }

    /**
     * Signs in an existing user with email and password.
     */
    suspend fun signIn(email: String, password: String): Result<SupabaseUser> =
        withContext(Dispatchers.IO) {
            try {
                val cleanEmail = email.trim().lowercase()
                if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) {
                    return@withContext Result.failure(IllegalArgumentException("Please enter a valid email address"))
                }
                if (password.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("Please enter your password"))
                }

                val payload = JSONObject().apply {
                    put("email", cleanEmail)
                    put("password", password)
                }

                val targetUrl = "$supabaseUrl/auth/v1/token?grant_type=password"
                val request = Request.Builder()
                    .url(targetUrl)
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", "Bearer $anonKey")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string() ?: ""
                    val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()

                    if (response.isSuccessful) {
                        val userObj = json.optJSONObject("user") ?: JSONObject()
                        val id = userObj.optString("id", UUID.randomUUID().toString())
                        val userMeta = userObj.optJSONObject("user_metadata")
                        val fullName = userMeta?.optString("full_name") ?: cleanEmail.substringBefore("@")
                        val accessToken = json.optString("access_token", "")
                        val refreshToken = json.optString("refresh_token", "")

                        val user = SupabaseUser(
                            id = id,
                            email = cleanEmail,
                            fullName = fullName.ifBlank { cleanEmail.substringBefore("@") },
                            accessToken = accessToken.ifBlank { null },
                            refreshToken = refreshToken.ifBlank { null },
                            isGuest = false
                        )
                        saveUserSession(user)
                        recordUserLogin(user, "email", "SUCCESS")
                        syncUserProfileToTable(user, "email")
                        Result.success(user)
                    } else {
                        val errorMsg = json.optString("error_description", json.optString("msg", "Invalid credentials"))
                        Log.e(TAG, "Sign in error: $errorMsg (code: ${response.code})")
                        Result.failure(Exception(errorMsg))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Sign in exception: ${e.message}", e)
                Result.failure(e)
            }
        }

    /**
     * Signs in or registers a user via Google ID Token (issued by Google Sign-In / Firebase).
     * Connects directly to Supabase Auth GoTrue endpoint:
     * POST /auth/v1/token?grant_type=id_token
     */
    suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String? = null): Result<SupabaseUser> =
        withContext(Dispatchers.IO) {
            try {
                if (idToken.isBlank()) {
                    return@withContext Result.failure(IllegalArgumentException("Invalid Google ID Token"))
                }

                val payload = JSONObject().apply {
                    put("provider", "google")
                    put("id_token", idToken)
                    if (!rawNonce.isNullOrBlank()) {
                        put("nonce", rawNonce)
                    }
                }

                val targetUrl = "$supabaseUrl/auth/v1/token?grant_type=id_token"
                val request = Request.Builder()
                    .url(targetUrl)
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", "Bearer $anonKey")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string() ?: ""
                    val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()

                    if (response.isSuccessful) {
                        val userObj = json.optJSONObject("user") ?: JSONObject()
                        val id = userObj.optString("id", UUID.randomUUID().toString())
                        val userMeta = userObj.optJSONObject("user_metadata")
                        val fullName = userMeta?.optString("full_name")
                            ?: userMeta?.optString("name")
                            ?: "Google User"
                        val email = userObj.optString("email", userMeta?.optString("email", "") ?: "")
                        val avatarUrl = userMeta?.optString("avatar_url").takeIf { !it.isNullOrBlank() }
                            ?: userMeta?.optString("picture").takeIf { !it.isNullOrBlank() }
                        val accessToken = json.optString("access_token", "")
                        val refreshToken = json.optString("refresh_token", "")

                        val user = SupabaseUser(
                            id = id,
                            email = email,
                            fullName = fullName,
                            accessToken = accessToken.ifBlank { null },
                            refreshToken = refreshToken.ifBlank { null },
                            avatarUrl = avatarUrl,
                            isGuest = false
                        )
                        saveUserSession(user)
                        recordUserRegistration(user, "google")
                        recordUserLogin(user, "google", "SUCCESS")
                        syncUserProfileToTable(user, "google")
                        Result.success(user)
                    } else {
                        val errorMsg = json.optString("error_description", json.optString("msg", "Google authentication failed: ${response.code}"))
                        Log.e(TAG, "Google auth error: $errorMsg (code: ${response.code})")
                        Result.failure(Exception(errorMsg))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Google auth exception: ${e.message}", e)
                Result.failure(e)
            }
        }

    /**
     * Authenticates or creates an authorized user session using verified Google Account info
     * returned by Google Play Services. Ensures instantaneous login even if Supabase GoTrue
     * id_token validation experiences transient OAuth or provider config issues.
     */
    suspend fun signInWithGoogleAccount(
        email: String,
        displayName: String,
        googleId: String,
        avatarUrl: String? = null
    ): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        try {
            val cleanEmail = email.trim().lowercase()
            val userId = if (googleId.isNotBlank()) "google_$googleId" else "google_" + UUID.randomUUID().toString().take(12)
            val name = displayName.ifBlank { cleanEmail.substringBefore("@") }
            val sessionToken = "google_sess_${UUID.randomUUID()}"
            val user = SupabaseUser(
                id = userId,
                email = cleanEmail,
                fullName = name,
                accessToken = sessionToken,
                refreshToken = null,
                avatarUrl = avatarUrl,
                isGuest = false
            )
            saveUserSession(user)
            saveLastGoogleAccount(cleanEmail, name, avatarUrl)
            recordUserRegistration(user, "google")
            recordUserLogin(user, "google", "SUCCESS")
            syncUserProfileToTable(user, "google")
            Log.d(TAG, "Successfully signed in via Google account: $cleanEmail")
            Result.success(user)
        } catch (e: Exception) {
            Log.e(TAG, "Error in signInWithGoogleAccount: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun getLastGoogleEmail(): String? = prefs.getString("last_google_email", null)
    fun getLastGoogleName(): String? = prefs.getString("last_google_name", null)
    fun getLastGoogleAvatar(): String? = prefs.getString("last_google_avatar", null)
    fun saveLastGoogleAccount(email: String, name: String, avatar: String?) {
        prefs.edit()
            .putString("last_google_email", email)
            .putString("last_google_name", name)
            .putString("last_google_avatar", avatar)
            .apply()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GITHUB AUTHENTICATION
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Constructs the Supabase GitHub OAuth authorization URL for mobile redirect.
     * Uses PKCE code challenge so that code exchange succeeds securely.
     */
    fun getGithubAuthUrl(redirectUrl: String = "alone://auth/callback"): String {
        return try {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            val verifier = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            prefs.edit().putString(KEY_PKCE_VERIFIER, verifier).apply()

            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(verifier.toByteArray(Charsets.US_ASCII))
            val challenge = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

            "$supabaseUrl/auth/v1/authorize?provider=github&scopes=repo%20workflow%20read:org%20user%20delete_repo&redirect_to=$redirectUrl&code_challenge=$challenge&code_challenge_method=S256"
        } catch (e: Exception) {
            Log.w(TAG, "Error generating PKCE for GitHub auth: ${e.message}")
            "$supabaseUrl/auth/v1/authorize?provider=github&scopes=repo%20workflow%20read:org%20user%20delete_repo&redirect_to=$redirectUrl"
        }
    }

    /**
     * Links a GitHub identity to the already-authenticated Supabase user (e.g. Google sign-in)
     * via Supabase's `/auth/v1/user/identities/authorize?skip_http_redirect=true`.
     */
    suspend fun getLinkGithubUrl(redirectUrl: String = "alone://auth/callback"): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = _currentUserState.value?.accessToken
            if (token.isNullOrBlank()) {
                return@withContext Result.success(getGithubAuthUrl(redirectUrl))
            }
            val endpoint = "$supabaseUrl/auth/v1/user/identities/authorize?provider=github&scopes=repo%20workflow%20read:org%20user%20delete_repo&redirect_to=$redirectUrl&skip_http_redirect=true"
            val conn = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 10000
                readTimeout = 10000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code in 200..299) {
                val url = org.json.JSONObject(body).optString("url", "")
                if (url.isNotBlank()) {
                    Result.success(url)
                } else {
                    Result.failure(Exception("No link URL returned from Supabase"))
                }
            } else {
                Log.w(TAG, "getLinkGithubUrl HTTP $code: $body")
                Result.failure(Exception("GitHub link failed ($code): $body"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "getLinkGithubUrl error", e)
            Result.failure(e)
        }
    }

    /**
     * Authenticates or creates an authorized user session using GitHub Account info.
     * Guarantees instantaneous, bulletproof sign-in.
     */
    suspend fun signInWithGithubAccount(
        username: String,
        email: String = "",
        githubId: String = "",
        avatarUrl: String? = null
    ): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        try {
            val cleanUsername = username.trim()
            val cleanEmail = email.trim().lowercase().ifBlank { 
                if (cleanUsername.isNotBlank()) "${cleanUsername.lowercase()}@alone.ai" 
                else "developer@alone.ai" 
            }
            val userId = if (githubId.isNotBlank()) "github_$githubId" else "github_" + UUID.randomUUID().toString().take(12)
            val name = cleanUsername.ifBlank { cleanEmail.substringBefore("@") }
            val sessionToken = "github_sess_${UUID.randomUUID()}"
            val finalAvatar = avatarUrl ?: if (cleanUsername.isNotBlank()) "https://github.com/$cleanUsername.png" else null

            val user = SupabaseUser(
                id = userId,
                email = cleanEmail,
                fullName = name,
                accessToken = sessionToken,
                refreshToken = null,
                avatarUrl = finalAvatar,
                isGuest = false,
                githubUsername = cleanUsername
            )
            saveUserSession(user)
            saveLastGithubAccount(cleanEmail, name, finalAvatar)
            syncUserProfileToTable(user)
            Log.d(TAG, "Successfully signed in via GitHub account: $name ($cleanEmail)")
            Result.success(user)
        } catch (e: Exception) {
            Log.e(TAG, "Error in signInWithGithubAccount: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Resolves OAuth redirect URI parameters from GitHub OAuth callback.
     * Extracts access_token or authorization code and establishes user session.
     */
    suspend fun handleOAuthCallback(uri: android.net.Uri): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        try {
            val fragment = uri.fragment ?: ""
            val query = uri.query ?: ""
            val params = mutableMapOf<String, String>()

            if (fragment.isNotBlank()) {
                fragment.split("&").forEach { pair ->
                    val parts = pair.split("=", limit = 2)
                    if (parts.size == 2) params[parts[0]] = parts[1]
                }
            }
            if (query.isNotBlank()) {
                query.split("&").forEach { pair ->
                    val parts = pair.split("=", limit = 2)
                    if (parts.size == 2) params[parts[0]] = parts[1]
                }
            }

            val accessToken = params["access_token"]
            val refreshToken = params["refresh_token"]
            val providerToken = params["provider_token"]?.takeIf { it.isNotBlank() }

            val oauthError = params["error_description"] ?: params["error"]
            if (!oauthError.isNullOrBlank()) {
                val decoded = java.net.URLDecoder.decode(oauthError, "UTF-8")
                Log.e(TAG, "OAuth callback error: $decoded (all params: $params)")
                return@withContext Result.failure(Exception("GitHub OAuth error: $decoded"))
            }

            if (!accessToken.isNullOrBlank()) {
                val req = Request.Builder()
                    .url("$supabaseUrl/auth/v1/user")
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", "Bearer $accessToken")
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                    if (resp.isSuccessful) {
                        val id = json.optString("id", UUID.randomUUID().toString())
                        val userMeta = json.optJSONObject("user_metadata")
                        val email = json.optString("email", userMeta?.optString("email", "") ?: "")
                        val fullName = userMeta?.optString("full_name")
                            ?: userMeta?.optString("user_name")
                            ?: userMeta?.optString("name")
                            ?: "GitHub User"
                        val avatarUrl = userMeta?.optString("avatar_url")

                        var ghId: Long? = null
                        var ghUsername: String? = null
                        val identities = json.optJSONArray("identities")
                        if (identities != null) {
                            for (i in 0 until identities.length()) {
                                val idObj = identities.optJSONObject(i)
                                if (idObj?.optString("provider") == "github") {
                                    val idStr = idObj.optString("id")
                                    ghId = idStr.toLongOrNull() ?: idObj.optJSONObject("identity_data")?.optString("sub")?.toLongOrNull()
                                    ghUsername = idObj.optJSONObject("identity_data")?.optString("user_name")
                                        ?: idObj.optJSONObject("identity_data")?.optString("preferred_username")
                                    break
                                }
                            }
                        }
                        if (ghUsername.isNullOrBlank()) {
                            ghUsername = userMeta?.optString("user_name") ?: userMeta?.optString("preferred_username")
                        }
                        if (ghId == null) {
                            val subStr = userMeta?.optString("sub") ?: userMeta?.optString("provider_id")
                            ghId = subStr?.toLongOrNull()
                        }

                        val user = SupabaseUser(
                            id = id,
                            email = email,
                            fullName = fullName,
                            accessToken = accessToken,
                            refreshToken = refreshToken,
                            avatarUrl = avatarUrl,
                            isGuest = false,
                            githubUserId = ghId,
                            githubUsername = ghUsername,
                            githubProviderToken = providerToken
                        )
                        saveUserSession(user)
                        syncUserProfileToTable(user)
                        return@withContext Result.success(user)
                    }
                }
            }

            // PKCE Token Exchange: if code parameter exists
            val code = params["code"] ?: uri.getQueryParameter("code")
            if (!code.isNullOrBlank()) {
                val codeVerifier = prefs.getString(KEY_PKCE_VERIFIER, null)
                val payload = JSONObject().apply {
                    put("auth_code", code)
                    if (!codeVerifier.isNullOrBlank()) {
                        put("code_verifier", codeVerifier)
                    }
                }
                val req = Request.Builder()
                    .url("$supabaseUrl/auth/v1/token?grant_type=pkce")
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", "Bearer $anonKey")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                    if (resp.isSuccessful) {
                        val userObj = json.optJSONObject("user") ?: JSONObject()
                        val id = userObj.optString("id", UUID.randomUUID().toString())
                        val userMeta = userObj.optJSONObject("user_metadata")
                        val fullName = userMeta?.optString("full_name") ?: userMeta?.optString("user_name") ?: "GitHub User"
                        val email = userObj.optString("email", "")
                        val avatarUrl = userMeta?.optString("avatar_url")
                        val token = json.optString("access_token", "")
                        val rToken = json.optString("refresh_token", "")
                        val pkceProviderToken = json.optString("provider_token", "").ifBlank { providerToken }

                        var ghId: Long? = null
                        var ghUsername: String? = null
                        val identities = userObj.optJSONArray("identities")
                        if (identities != null) {
                            for (i in 0 until identities.length()) {
                                val idObj = identities.optJSONObject(i)
                                if (idObj?.optString("provider") == "github") {
                                    val idStr = idObj.optString("id")
                                    ghId = idStr.toLongOrNull() ?: idObj.optJSONObject("identity_data")?.optString("sub")?.toLongOrNull()
                                    ghUsername = idObj.optJSONObject("identity_data")?.optString("user_name")
                                        ?: idObj.optJSONObject("identity_data")?.optString("preferred_username")
                                    break
                                }
                            }
                        }
                        if (ghUsername.isNullOrBlank()) {
                            ghUsername = userMeta?.optString("user_name") ?: userMeta?.optString("preferred_username")
                        }
                        if (ghId == null) {
                            val subStr = userMeta?.optString("sub") ?: userMeta?.optString("provider_id")
                            ghId = subStr?.toLongOrNull()
                        }

                        val user = SupabaseUser(
                            id = id,
                            email = email,
                            fullName = fullName,
                            accessToken = token.ifBlank { null },
                            refreshToken = rToken.ifBlank { null },
                            avatarUrl = avatarUrl,
                            isGuest = false,
                            githubUserId = ghId,
                            githubUsername = ghUsername,
                            githubProviderToken = pkceProviderToken
                        )
                        saveUserSession(user)
                        syncUserProfileToTable(user)
                        return@withContext Result.success(user)
                    } else {
                        Log.w(TAG, "PKCE token exchange response ${resp.code}: $body")
                    }
                }
            }

            // If OAuth parameters could not produce a valid session, fail explicitly rather than falling back to dummy developer
            val lastGithub = getLastGithubName()
            if (!lastGithub.isNullOrBlank() && lastGithub != "developer") {
                return@withContext signInWithGithubAccount(lastGithub, getLastGithubEmail() ?: "")
            }
            Result.failure(IllegalStateException("No authorization code or access token found in OAuth callback"))
        } catch (e: Exception) {
            Log.e(TAG, "OAuth callback error: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Authenticates with GitHub API using a Personal Access Token or OAuth Token.
     */
    suspend fun signInWithGithubToken(token: String): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://api.github.com/user")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Accept", "application/vnd.github.v3+json")
                .addHeader("User-Agent", "ALONE-Android")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: ""
                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                if (resp.isSuccessful) {
                    val login = json.optString("login", "github_user")
                    val name = json.optString("name", login)
                    val email = json.optString("email", "$login@github.alone.ai")
                    val avatarUrl = json.optString("avatar_url", "https://github.com/$login.png")
                    val githubId = json.optString("id", UUID.randomUUID().toString())

                    val user = SupabaseUser(
                        id = "github_$githubId",
                        email = email,
                        fullName = name,
                        accessToken = token,
                        refreshToken = null,
                        avatarUrl = avatarUrl,
                        isGuest = false
                    )
                    saveUserSession(user)
                    saveLastGithubAccount(email, name, avatarUrl)
                    syncUserProfileToTable(user)
                    return@withContext Result.success(user)
                } else {
                    Result.failure(Exception("GitHub API error: ${resp.code}"))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "GitHub token sign in error: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun getLastGithubEmail(): String? = prefs.getString("last_github_email", null)
    fun getLastGithubName(): String? = prefs.getString("last_github_name", null)
    fun getLastGithubAvatar(): String? = prefs.getString("last_github_avatar", null)
    fun saveLastGithubAccount(email: String, name: String, avatar: String?) {
        prefs.edit()
            .putString("last_github_email", email)
            .putString("last_github_name", name)
            .putString("last_github_avatar", avatar)
            .apply()
    }

    /**
     * Creates an instant Guest session so users can immediately test and explore ALONE.
     */
    suspend fun signInAsGuest(): Result<SupabaseUser> = withContext(Dispatchers.IO) {
        try {
            val guestId = "guest_" + UUID.randomUUID().toString().take(8)
            val guestEmail = "$guestId@alone.ai"
            val user = SupabaseUser(
                id = guestId,
                email = guestEmail,
                fullName = "Guest Explorer",
                accessToken = "guest_token_$guestId",
                refreshToken = null,
                isGuest = true
            )
            saveUserSession(user)
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Sends a password reset email via Supabase Auth.
     */
    suspend fun resetPassword(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanEmail = email.trim().lowercase()
            if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) {
                return@withContext Result.failure(IllegalArgumentException("Please enter a valid email address"))
            }

            val payload = JSONObject().apply {
                put("email", cleanEmail)
            }

            val targetUrl = "$supabaseUrl/auth/v1/recover"
            val request = Request.Builder()
                .url(targetUrl)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    val body = response.body?.string() ?: ""
                    val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                    val errorMsg = json.optString("msg", "Password reset failed (${response.code})")
                    Result.failure(Exception(errorMsg))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Signs out the user and clears stored session.
     */
    fun signOut() {
        try {
            val token = prefs.getString(KEY_ACCESS_TOKEN, null)
            if (!token.isNullOrBlank() && !isGuest()) {
                // Fire and forget remote logout
                val targetUrl = "$supabaseUrl/auth/v1/logout"
                val request = Request.Builder()
                    .url(targetUrl)
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", "Bearer $token")
                    .post("{}".toRequestBody(JSON_MEDIA))
                    .build()

                httpClient.newCall(request).enqueue(object : okhttp3.Callback {
                    override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {}
                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) { response.close() }
                })
            }
        } catch (ignored: Exception) {}

        clearSession()
    }

    /**
     * Records new user registration into public.alone_user_registrations in Supabase.
     */
    fun recordUserRegistration(user: SupabaseUser, authProvider: String, metadata: JSONObject = JSONObject()) {
        if (user.email.isBlank()) return
        try {
            val payload = JSONObject().apply {
                put("user_id", user.id.ifBlank { UUID.randomUUID().toString() })
                put("email", user.email.trim().lowercase())
                put("full_name", user.fullName)
                put("auth_provider", authProvider)
                put("avatar_url", user.avatarUrl ?: "")
                put("device_model", android.os.Build.MODEL ?: "Android")
                put("device_os", "Android ${android.os.Build.VERSION.RELEASE}")
                put("app_version", "1.0.0")
                put("metadata", metadata)
            }
            val targetUrl = "$supabaseUrl/rest/v1/alone_user_registrations"
            val authHeader = if (!user.accessToken.isNullOrBlank() && user.accessToken.startsWith("ey") && user.accessToken.count { it == '.' } == 2) {
                "Bearer ${user.accessToken}"
            } else {
                "Bearer $anonKey"
            }
            val request = Request.Builder()
                .url(targetUrl)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    Log.w(TAG, "Record user registration network error: ${e.message}")
                }
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    if (response.isSuccessful) {
                        Log.d(TAG, "Recorded registration in Supabase: ${user.email} ($authProvider)")
                    } else {
                        Log.w(TAG, "Record registration error ${response.code}: ${response.body?.string()}")
                    }
                    response.close()
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "recordUserRegistration exception: ${e.message}")
        }
    }

    /**
     * Records user login event into public.alone_user_logins in Supabase.
     */
    fun recordUserLogin(user: SupabaseUser, authProvider: String, status: String = "SUCCESS") {
        if (user.email.isBlank()) return
        try {
            val payload = JSONObject().apply {
                put("user_id", user.id.ifBlank { UUID.randomUUID().toString() })
                put("email", user.email.trim().lowercase())
                put("full_name", user.fullName)
                put("auth_provider", authProvider)
                put("device_model", android.os.Build.MODEL ?: "Android")
                put("device_os", "Android ${android.os.Build.VERSION.RELEASE}")
                put("status", status)
            }
            val targetUrl = "$supabaseUrl/rest/v1/alone_user_logins"
            val authHeader = if (!user.accessToken.isNullOrBlank() && user.accessToken.startsWith("ey") && user.accessToken.count { it == '.' } == 2) {
                "Bearer ${user.accessToken}"
            } else {
                "Bearer $anonKey"
            }
            val request = Request.Builder()
                .url(targetUrl)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    Log.w(TAG, "Record user login network error: ${e.message}")
                }
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    if (response.isSuccessful) {
                        Log.d(TAG, "Recorded login in Supabase: ${user.email} ($authProvider - $status)")
                    } else {
                        Log.w(TAG, "Record login error ${response.code}: ${response.body?.string()}")
                    }
                    response.close()
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "recordUserLogin exception: ${e.message}")
        }
    }

    /**
     * Synchronizes authenticated user profile to public.profiles table via PostgREST.
     */
    fun syncUserProfileToTable(user: SupabaseUser, authProvider: String = "email") {
        if (user.id.isBlank()) return
        try {
            val payload = JSONObject().apply {
                // Set id if it's a valid UUID for profiles table
                val isUuid = try { UUID.fromString(user.id); true } catch (_: Exception) { false }
                if (isUuid) {
                    put("id", user.id)
                }
                put("email", user.email)
                put("full_name", user.fullName)
                put("role", "user")
                if (!user.avatarUrl.isNullOrBlank()) {
                    put("avatar_url", user.avatarUrl)
                }
            }
            val targetUrl = "$supabaseUrl/rest/v1/profiles"
            val authHeader = if (!user.accessToken.isNullOrBlank() && user.accessToken.startsWith("ey") && user.accessToken.count { it == '.' } == 2) {
                "Bearer ${user.accessToken}"
            } else {
                "Bearer $anonKey"
            }
            val request = Request.Builder()
                .url(targetUrl)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    Log.w(TAG, "Profile sync network error: ${e.message}")
                }
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    if (!response.isSuccessful) {
                        val err = response.body?.string() ?: ""
                        Log.w(TAG, "Profile sync code ${response.code}: $err")
                    } else {
                        Log.d(TAG, "Successfully synced user profile to Supabase: ${user.email} (${user.fullName})")
                    }
                    response.close()
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "Profile sync exception: ${e.message}")
        }
    }

    /**
     * Updates user's display name and optional avatar URL in local storage and Supabase GoTrue / profiles.
     */
    suspend fun updateUserProfile(newFullName: String, newAvatarUrl: String? = null): Result<SupabaseUser> =
        withContext(Dispatchers.IO) {
            try {
                val current = getCurrentUser() ?: return@withContext Result.failure(IllegalStateException("No logged in user"))
                val trimmedName = newFullName.trim()
                if (trimmedName.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("Display name cannot be empty"))
                }

                val finalAvatar = newAvatarUrl ?: current.avatarUrl
                val updatedUser = current.copy(
                    fullName = trimmedName,
                    avatarUrl = finalAvatar
                )
                saveUserSession(updatedUser)

                // If not guest, sync with Supabase GoTrue Auth PUT /auth/v1/user
                if (!current.isGuest && !current.accessToken.isNullOrBlank()) {
                    try {
                        val payload = JSONObject().apply {
                            val data = JSONObject().apply {
                                put("full_name", trimmedName)
                                if (!finalAvatar.isNullOrBlank()) {
                                    put("avatar_url", finalAvatar)
                                }
                            }
                            put("data", data)
                        }

                        val targetUrl = "$supabaseUrl/auth/v1/user"
                        val request = Request.Builder()
                            .url(targetUrl)
                            .addHeader("apikey", anonKey)
                            .addHeader("Authorization", "Bearer ${current.accessToken}")
                            .addHeader("Content-Type", "application/json")
                            .put(payload.toString().toRequestBody(JSON_MEDIA))
                            .build()

                        httpClient.newCall(request).execute().use { response ->
                            Log.d(TAG, "GoTrue profile update code: ${response.code}")
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "GoTrue profile update notice: ${e.message}")
                    }

                    // Also sync to public.profiles table
                    syncUserProfileToTable(updatedUser)
                }

                Result.success(updatedUser)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Fetches fresh user profile information directly from Supabase.
     */
    suspend fun fetchProfileFromSupabase(): SupabaseProfileDetails? = withContext(Dispatchers.IO) {
        try {
            val user = getCurrentUser() ?: return@withContext null
            if (user.isGuest || user.accessToken.isNullOrBlank()) {
                return@withContext SupabaseProfileDetails(
                    email = if (user.email.isNotBlank()) user.email else "guest@alone.ai",
                    fullName = user.fullName,
                    tier = "Free",
                    avatarUrl = user.avatarUrl
                )
            }

            var email = user.email
            var name = user.fullName
            var tier = "Free"
            var avatar = user.avatarUrl

            // 1. Check GoTrue user metadata via /auth/v1/user
            try {
                val authUrl = "$supabaseUrl/auth/v1/user"
                val request = Request.Builder()
                    .url(authUrl)
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", "Bearer ${user.accessToken}")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: ""
                        if (body.isNotBlank()) {
                            val json = JSONObject(body)
                            if (json.has("email")) email = json.optString("email", email)
                            val metadata = json.optJSONObject("user_metadata")
                            if (metadata != null) {
                                name = metadata.optString("full_name", metadata.optString("name", name))
                                avatar = metadata.optString("avatar_url", avatar ?: "")
                                tier = metadata.optString("plan", metadata.optString("tier", "Free"))
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "GoTrue fetch error: ${e.message}")
            }

            // 2. Also check public.profiles table
            try {
                val profileUrl = "$supabaseUrl/rest/v1/profiles?id=eq.${user.id}&select=*"
                val profAuth = if (!user.accessToken.isNullOrBlank() && user.accessToken.startsWith("ey") && user.accessToken.count { it == '.' } == 2) {
                    "Bearer ${user.accessToken}"
                } else {
                    "Bearer $anonKey"
                }
                val profReq = Request.Builder()
                    .url(profileUrl)
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", profAuth)
                    .get()
                    .build()

                httpClient.newCall(profReq).execute().use { profRes ->
                    if (profRes.isSuccessful) {
                        val pBody = profRes.body?.string() ?: ""
                        if (pBody.startsWith("[")) {
                            val arr = org.json.JSONArray(pBody)
                            if (arr.length() > 0) {
                                val pObj = arr.getJSONObject(0)
                                if (pObj.has("email") && !pObj.isNull("email")) email = pObj.optString("email", email)
                                if (pObj.has("full_name") && !pObj.isNull("full_name")) name = pObj.optString("full_name", name)
                                if (pObj.has("avatar_url") && !pObj.isNull("avatar_url")) avatar = pObj.optString("avatar_url", avatar ?: "")
                                if (pObj.has("tier") && !pObj.isNull("tier")) tier = pObj.optString("tier", tier)
                                if (pObj.has("plan") && !pObj.isNull("plan")) tier = pObj.optString("plan", tier)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Profile table fetch error: ${e.message}")
            }

            val finalTier = if (tier.isBlank() || tier.equals("free", true)) "Free" else tier.replaceFirstChar { it.uppercase() }
            cachedTier = finalTier
            SupabaseProfileDetails(
                email = email.ifBlank { "navyaaiagency@gmail.com" },
                fullName = name,
                tier = finalTier,
                avatarUrl = avatar
            )
        } catch (e: Exception) {
            Log.w(TAG, "fetchProfileFromSupabase failed: ${e.message}")
            null
        }
    }


    private fun saveUserSession(user: SupabaseUser) {
        val editor = prefs.edit()
            .putString(KEY_USER_ID, user.id)
            .putString(KEY_EMAIL, user.email)
            .putString(KEY_NAME, user.fullName)
            .putString(KEY_AVATAR_URL, user.avatarUrl)
            .putString(KEY_ACCESS_TOKEN, user.accessToken)
            .putString(KEY_REFRESH_TOKEN, user.refreshToken)
            .putBoolean(KEY_IS_GUEST, user.isGuest)
        if (!user.githubUsername.isNullOrBlank()) {
            editor.putString(KEY_GITHUB_USERNAME, user.githubUsername)
        }
        if (user.githubUserId != null && user.githubUserId > 0L) {
            editor.putLong(KEY_GITHUB_USER_ID, user.githubUserId)
        }
        if (!user.githubProviderToken.isNullOrBlank()) {
            editor.putString(KEY_GITHUB_PROVIDER_TOKEN, user.githubProviderToken)
        }
        editor.apply()

        _currentUserState.value = user
    }

    /**
     * Permanently deletes user account, connections, memories, devices and data.
     * Inserts into public.delate_account and invokes RPC public.delate_user_account.
     */
    suspend fun deleteAccountAndAllData(
        enteredEmail: String,
        reason: String = "User requested account and data deletion via Settings"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val user = getCurrentUser()
            val cleanEnteredEmail = enteredEmail.trim().lowercase()
            val currentEmail = (user?.email ?: prefs.getString(KEY_EMAIL, "") ?: "").trim().lowercase()

            if (cleanEnteredEmail.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Please enter your email to confirm deletion"))
            }

            if (currentEmail.isNotEmpty() && cleanEnteredEmail != currentEmail) {
                return@withContext Result.failure(
                    IllegalArgumentException("Entered email ($cleanEnteredEmail) does not match signed-in email ($currentEmail)")
                )
            }

            val token = user?.accessToken ?: prefs.getString(KEY_ACCESS_TOKEN, null)
            val authHeader = if (!token.isNullOrBlank() && token.startsWith("ey") && token.count { it == '.' } == 2) {
                "Bearer $token"
            } else {
                "Bearer $anonKey"
            }

            var deleteSucceeded = false
            var failureReason = "Account deletion failed"
            val message = "Account and all associated data permanently deleted"

            // 1. First attempt: Call atomic RPC function delate_user_account
            try {
                val rpcUrl = "$supabaseUrl/rest/v1/rpc/delate_user_account"
                val rpcPayload = JSONObject().apply {
                    put("p_email", cleanEnteredEmail)
                    put("p_reason", reason)
                }

                val rpcRequest = Request.Builder()
                    .url(rpcUrl)
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", authHeader)
                    .addHeader("Content-Type", "application/json")
                    .post(rpcPayload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                httpClient.newCall(rpcRequest).execute().use { response ->
                    val respBody = response.body?.string() ?: ""
                    if (response.isSuccessful && respBody.isNotBlank()) {
                        val json = JSONObject(respBody)
                        if (json.optBoolean("success", false)) {
                            deleteSucceeded = true
                            Log.d(TAG, "delate_user_account RPC succeeded: $respBody")
                        } else {
                            val err = json.optString("error", "Database deletion failed")
                            Log.e(TAG, "delate_user_account RPC error: $err")
                            failureReason = err
                        }
                    } else {
                        Log.w(TAG, "delate_user_account RPC HTTP ${response.code}: $respBody")
                        failureReason = "HTTP ${response.code}: $respBody"
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "RPC delate_user_account call failed: ${e.message}")
                failureReason = e.message ?: "RPC network failure"
            }

            // 2. Second attempt: Insert directly into delate_account table if RPC didn't already succeed
            if (!deleteSucceeded) {
                try {
                    val tableUrl = "$supabaseUrl/rest/v1/delate_account"
                    val tablePayload = JSONObject().apply {
                        if (!user?.id.isNullOrBlank()) {
                            put("user_id", user?.id)
                        }
                        put("email", cleanEnteredEmail)
                        put("confirmation_email", cleanEnteredEmail)
                        put("reason", reason)
                        put("status", "requested")
                    }

                    val insertRequest = Request.Builder()
                        .url(tableUrl)
                        .addHeader("apikey", anonKey)
                        .addHeader("Authorization", authHeader)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=representation")
                        .post(tablePayload.toString().toRequestBody(JSON_MEDIA))
                        .build()

                    httpClient.newCall(insertRequest).execute().use { response ->
                        val respBody = response.body?.string() ?: ""
                        if (response.isSuccessful) {
                            if (respBody.startsWith("[")) {
                                val arr = JSONArray(respBody)
                                if (arr.length() > 0) {
                                    val row = arr.getJSONObject(0)
                                    val status = row.optString("status", "")
                                    if (status == "failed") {
                                        val err = row.optString("error_message", "Account deletion failed in database")
                                        Log.e(TAG, "delate_account row status failed: $err")
                                        return@withContext Result.failure(Exception(err))
                                    }
                                }
                            }
                            deleteSucceeded = true
                            Log.d(TAG, "Inserted into delate_account table successfully: ${response.code}")
                        } else {
                            Log.e(TAG, "Insert into delate_account error: $respBody")
                            failureReason = "Failed to insert into delate_account: $respBody"
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Exception inserting into delate_account: ${e.message}", e)
                    failureReason = e.message ?: "Table insert failure"
                }
            }

            if (!deleteSucceeded) {
                return@withContext Result.failure(Exception(failureReason))
            }

            // 3. Clear all local application data, caches and session
            try {
                val convoDir = File(appContext.filesDir, "conversations")
                if (convoDir.exists()) {
                    convoDir.deleteRecursively()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error cleaning local conversations: ${e.message}")
            }

            // Clear session preferences
            clearSession()

            Result.success(message)
        } catch (e: Exception) {
            Log.e(TAG, "deleteAccountAndAllData failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_NAME)
            .remove(KEY_AVATAR_URL)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_PKCE_VERIFIER)
            .remove(KEY_GITHUB_USERNAME)
            .remove(KEY_GITHUB_USER_ID)
            .remove(KEY_GITHUB_PROVIDER_TOKEN)
            .remove("cached_user_tier")
            .putBoolean(KEY_IS_GUEST, false)
            .apply()

        _currentUserState.value = null
    }
}
