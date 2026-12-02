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
     * Reads separate GitHub account, installation, and repository state directly from Supabase
     * (github_connections, github_installations, github_repositories).
     */
    suspend fun getStatus(explicitUid: String? = null): Result<GitHubAuthorizationStatus> = withContext(Dispatchers.IO) {
        try {
            val uid = explicitUid ?: authManager.currentUserState.value?.id
            val token = authManager.currentUserState.value?.accessToken
            if (uid.isNullOrBlank() || token.isNullOrBlank()) {
                return@withContext Result.failure(Exception("Not signed in to ALONE"))
            }

            val baseUrl = SupabaseAuthManager.DEFAULT_SUPABASE_URL
            val anonKey = SupabaseAuthManager.DEFAULT_ANON_KEY

            fun supabaseGet(path: String): org.json.JSONArray {
                val conn = (URL("$baseUrl/rest/v1/$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("apikey", anonKey)
                    setRequestProperty("Authorization", "Bearer $token")
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                val code = conn.responseCode
                if (code !in 200..299) return org.json.JSONArray()
                val text = BufferedReader(InputStreamReader(conn.inputStream)).readText()
                return org.json.JSONArray(text)
            }

            val conns = supabaseGet("github_connections?user_id=eq.$uid&is_active=eq.true&order=updated_at.desc&limit=1")
            val connObj = if (conns.length() > 0) conns.optJSONObject(0) else null

            val currentUser = authManager.currentUserState.value
            val directGhToken = authManager.getGithubProviderToken()
                ?: connObj?.optString("access_token", "")?.takeIf { it.isNotBlank() }

            var userProfile: GitHubUserProfile? = null
            val reposList = mutableListOf<GitHubRepository>()

            if (!directGhToken.isNullOrBlank()) {
                try {
                    val uConn = (URL("https://api.github.com/user").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("Authorization", "Bearer $directGhToken")
                        setRequestProperty("Accept", "application/vnd.github+json")
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    if (uConn.responseCode in 200..299) {
                        val uObj = JSONObject(BufferedReader(InputStreamReader(uConn.inputStream)).readText())
                        val login = uObj.optString("login", "")
                        userProfile = GitHubUserProfile(
                            uid = uid,
                            email = uObj.optString("email", "").ifBlank { currentUser?.email ?: "GitHub Connected" },
                            fullName = if (login.isNotBlank()) "@$login" else (currentUser?.fullName ?: "GitHub Account"),
                            avatarUrl = uObj.optString("avatar_url", null),
                            githubUsername = login,
                            githubUserId = uObj.optLong("id", 0L),
                            oauthStatus = "AUTHENTICATED"
                        )
                    }
                } catch (_: Exception) { }

                try {
                    val rConn = (URL("https://api.github.com/user/repos?sort=updated&per_page=30").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("Authorization", "Bearer $directGhToken")
                        setRequestProperty("Accept", "application/vnd.github+json")
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    if (rConn.responseCode in 200..299) {
                        val arr = org.json.JSONArray(BufferedReader(InputStreamReader(rConn.inputStream)).readText())
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let { reposList.add(GitHubRepository.fromJson(it)) }
                        }
                    }
                } catch (_: Exception) { }
            }

            if (reposList.isEmpty()) {
                val dbRepos = supabaseGet("github_repositories?user_id=eq.$uid&order=updated_at.desc")
                for (i in 0 until dbRepos.length()) {
                    dbRepos.optJSONObject(i)?.let { reposList.add(GitHubRepository.fromJson(it)) }
                }
            }

            if (userProfile == null) {
                userProfile = if (connObj != null) {
                    val ghUsername = connObj.optString("github_username", "")
                    GitHubUserProfile(
                        uid = uid,
                        email = connObj.optString("email", "").ifBlank { currentUser?.email ?: "GitHub Connected" },
                        fullName = if (ghUsername.isNotBlank()) "@$ghUsername" else (currentUser?.fullName ?: "GitHub Account"),
                        avatarUrl = connObj.optString("avatar_url", null) ?: currentUser?.avatarUrl,
                        githubUsername = ghUsername,
                        githubUserId = if (connObj.has("github_user_id") && !connObj.isNull("github_user_id")) connObj.optLong("github_user_id") else null,
                        oauthStatus = "AUTHENTICATED"
                    )
                } else if (currentUser != null && !currentUser.email.isNullOrBlank()) {
                    GitHubUserProfile(
                        uid = uid,
                        email = currentUser.email ?: "GitHub Connected",
                        fullName = currentUser.fullName?.takeIf { it.isNotBlank() } ?: "GitHub Account",
                        avatarUrl = currentUser.avatarUrl,
                        githubUsername = currentUser.fullName,
                        githubUserId = null,
                        oauthStatus = "AUTHENTICATED"
                    )
                } else {
                    null
                }
            }

            val instArr = supabaseGet("github_installations?user_id=eq.$uid&is_active=eq.true")
            val instList = mutableListOf<GitHubInstallation>()
            for (i in 0 until instArr.length()) {
                val inst = instArr.optJSONObject(i) ?: continue
                instList.add(
                    GitHubInstallation(
                        id = inst.optString("id", null),
                        installationId = inst.optLong("github_installation_id", 0L),
                        accountId = 0L,
                        accountLogin = inst.optString("account_login", userProfile?.githubUsername ?: "GitHub"),
                        accountType = inst.optString("account_type", "User"),
                        repositorySelection = inst.optString("repository_selection", "selected"),
                        repositoryCount = reposList.size,
                        repositories = reposList,
                        status = "ACTIVE"
                    )
                )
            }

            // If user has a GitHub connection or synced repos without a GitHub App installation row,
            // surface a virtual installation so the UI displays the authorized repositories.
            if (instList.isEmpty() && (userProfile != null || reposList.isNotEmpty())) {
                instList.add(
                    GitHubInstallation(
                        id = connObj?.optString("id", null),
                        installationId = 0L,
                        accountId = userProfile?.githubUserId ?: 0L,
                        accountLogin = userProfile?.githubUsername ?: "GitHub",
                        accountType = "User",
                        repositorySelection = "selected",
                        repositoryCount = reposList.size,
                        repositories = reposList,
                        status = "ACTIVE"
                    )
                )
            }

            Result.success(
                GitHubAuthorizationStatus(
                    isAuthenticated = userProfile != null,
                    userId = uid,
                    hasInstallation = instList.isNotEmpty(),
                    installations = instList,
                    totalRepositories = reposList.size,
                    userProfile = userProfile
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "getStatus error", e)
            Result.failure(e)
        }
    }

    /**
     * Authenticates a separate GitHub account via PAT, saves to Supabase `github_connections`,
     * fetches the user's repositories from GitHub, and saves them to `github_repositories`.
     */
    suspend fun connectGitHubWithToken(pat: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val uid = authManager.currentUserState.value?.id
            val jwt = authManager.currentUserState.value?.accessToken
            if (uid.isNullOrBlank() || jwt.isNullOrBlank()) {
                return@withContext Result.failure(Exception("Not signed in to ALONE"))
            }
            val cleanPat = pat.trim()
            if (cleanPat.isBlank()) {
                return@withContext Result.failure(Exception("GitHub token cannot be empty"))
            }

            // 1. Verify token with GitHub /user
            val ghConn = (URL("https://api.github.com/user").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $cleanPat")
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 10000
                readTimeout = 10000
            }
            if (ghConn.responseCode !in 200..299) {
                return@withContext Result.failure(Exception("Invalid GitHub token (HTTP ${ghConn.responseCode})"))
            }
            val ghUser = JSONObject(BufferedReader(InputStreamReader(ghConn.inputStream)).readText())
            val ghUsername = ghUser.optString("login", "")
            val ghUserId = ghUser.optLong("id", 0L)
            val ghEmail = ghUser.optString("email", "").ifBlank { null }
            val ghAvatar = ghUser.optString("avatar_url", "").ifBlank { null }

            val baseUrl = SupabaseAuthManager.DEFAULT_SUPABASE_URL
            val anonKey = SupabaseAuthManager.DEFAULT_ANON_KEY

            // 2. Deactivate old connections for this user, then insert new github_connections row
            (URL("$baseUrl/rest/v1/github_connections?user_id=eq.$uid").openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $jwt")
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write("""{"is_active":false}""".toByteArray()) }
                responseCode
            }

            val connPayload = JSONObject().apply {
                put("user_id", uid)
                put("github_user_id", ghUserId)
                put("github_username", ghUsername)
                if (ghEmail != null) put("email", ghEmail)
                if (ghAvatar != null) put("avatar_url", ghAvatar)
                put("access_token", cleanPat)
                put("scope", "repo,read:user")
                put("is_active", true)
            }
            val insertConn = (URL("$baseUrl/rest/v1/github_connections").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $jwt")
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(connPayload.toString().toByteArray()) }
            }
            if (insertConn.responseCode !in 200..299) {
                return@withContext Result.failure(Exception("Failed to save GitHub connection"))
            }

            // 3. Fetch repositories from GitHub & save to github_repositories
            val reposConn = (URL("https://api.github.com/user/repos?sort=updated&per_page=30").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $cleanPat")
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 10000
                readTimeout = 10000
            }
            if (reposConn.responseCode in 200..299) {
                val reposArr = org.json.JSONArray(BufferedReader(InputStreamReader(reposConn.inputStream)).readText())
                // Clear previous repos for user
                (URL("$baseUrl/rest/v1/github_repositories?user_id=eq.$uid").openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    setRequestProperty("apikey", anonKey)
                    setRequestProperty("Authorization", "Bearer $jwt")
                    responseCode
                }
                val batch = org.json.JSONArray()
                for (i in 0 until reposArr.length()) {
                    val r = reposArr.optJSONObject(i) ?: continue
                    val fullName = r.optString("full_name", "")
                    val ownerLogin = r.optJSONObject("owner")?.optString("login", ghUsername) ?: ghUsername
                    batch.put(JSONObject().apply {
                        put("user_id", uid)
                        put("github_repo_id", r.optLong("id", 0L))
                        put("full_name", fullName)
                        put("name", r.optString("name", ""))
                        put("owner", ownerLogin)
                        put("default_branch", r.optString("default_branch", "main"))
                        put("private", r.optBoolean("private", false))
                        put("is_selected", i == 0)
                        put("is_active", true)
                        put("html_url", r.optString("html_url", ""))
                    })
                }
                if (batch.length() > 0) {
                    (URL("$baseUrl/rest/v1/github_repositories").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        setRequestProperty("apikey", anonKey)
                        setRequestProperty("Authorization", "Bearer $jwt")
                        setRequestProperty("Content-Type", "application/json")
                        outputStream.use { it.write(batch.toString().toByteArray()) }
                        responseCode
                    }
                }
            }

            Result.success(true)
        } catch (e: Exception) {
            Log.e(TAG, "connectGitHubWithToken error", e)
            Result.failure(e)
        }
    }

    /**
     * Persists a GitHub App installation_id into Supabase (`github_connections`, `github_installations`)
     * and syncs authorized repositories from the backend into `github_repositories`.
     */
    suspend fun saveInstallationToSupabase(installationId: Long): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val user = authManager.currentUserState.value
            val uid = user?.id
            val jwt = user?.accessToken
            if (uid.isNullOrBlank() || jwt.isNullOrBlank()) {
                return@withContext Result.failure(Exception("Not signed in to ALONE"))
            }

            val baseUrl = SupabaseAuthManager.DEFAULT_SUPABASE_URL
            val anonKey = SupabaseAuthManager.DEFAULT_ANON_KEY

            // 1. Resolve real GitHub username (from avatar_url ID -> api.github.com/user/{id})
            var ghLogin = user.fullName?.takeIf { it.isNotBlank() } ?: "GitHub User"
            var ghUserId: Long? = null
            val avatarIdMatch = Regex("/u/(\\d+)").find(user.avatarUrl ?: "")
            val extractedId = avatarIdMatch?.groupValues?.getOrNull(1)?.toLongOrNull()
            if (extractedId != null) {
                ghUserId = extractedId
                try {
                    val ghUserConn = (URL("https://api.github.com/user/$extractedId").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("Accept", "application/vnd.github+json")
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    if (ghUserConn.responseCode in 200..299) {
                        val ghObj = JSONObject(BufferedReader(InputStreamReader(ghUserConn.inputStream)).readText())
                        val resolvedLogin = ghObj.optString("login", "")
                        if (resolvedLogin.isNotBlank()) ghLogin = resolvedLogin
                    }
                } catch (_: Exception) { }
            }



            // 2. Upsert github_connections row for this user
            val connCheck = (URL("$baseUrl/rest/v1/github_connections?user_id=eq.$uid&is_active=eq.true&limit=1").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $jwt")
            }
            val existingConns = if (connCheck.responseCode in 200..299) {
                org.json.JSONArray(BufferedReader(InputStreamReader(connCheck.inputStream)).readText())
            } else org.json.JSONArray()

            val storedGhToken = authManager.getGithubProviderToken()
            val connPayload = JSONObject().apply {
                put("user_id", uid)
                if (ghUserId != null) put("github_user_id", ghUserId)
                put("github_username", ghLogin)
                if (!user.email.isNullOrBlank()) put("email", user.email)
                if (!user.avatarUrl.isNullOrBlank()) put("avatar_url", user.avatarUrl)
                if (!storedGhToken.isNullOrBlank()) put("access_token", storedGhToken)
                put("scope", "repo,read:user")
                put("is_active", true)
            }
            (URL("$baseUrl/rest/v1/github_connections?on_conflict=user_id").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $jwt")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "resolution=merge-duplicates")
                outputStream.use { it.write(connPayload.toString().toByteArray()) }
                responseCode
            }

            // Sync GitHub fields into public.profiles
            val profilePatch = JSONObject().apply {
                put("auth_provider", "github")
                if (ghUserId != null) put("github_user_id", ghUserId)
                put("github_username", ghLogin)
                put("github_display_name", ghLogin)
                if (!user.email.isNullOrBlank()) {
                    put("email", user.email)
                    put("github_email", user.email)
                }
                if (!user.avatarUrl.isNullOrBlank()) {
                    put("avatar_url", user.avatarUrl)
                    put("github_avatar_url", user.avatarUrl)
                }
                if (!storedGhToken.isNullOrBlank()) put("github_access_token", storedGhToken)
            }
            (URL("$baseUrl/rest/v1/profiles?id=eq.$uid").openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $jwt")
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(profilePatch.toString().toByteArray()) }
                responseCode
            }

            // 2. Upsert github_installations row
            val instPayload = JSONObject().apply {
                put("user_id", uid)
                put("github_installation_id", installationId)
                put("account_login", ghLogin)
                put("account_type", "User")
                put("repository_selection", "selected")
                put("is_active", true)
            }
            (URL("$baseUrl/rest/v1/github_installations?on_conflict=github_installation_id").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $jwt")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "resolution=merge-duplicates")
                outputStream.use { it.write(instPayload.toString().toByteArray()) }
                responseCode
            }

            // 3. Refresh repositories from backend, with fallback to public GitHub API for ghLogin
            val reposRes = refreshRepositories(installationId)
            var repos = reposRes.getOrNull() ?: emptyList()
            if (repos.isEmpty() && ghLogin != "GitHub User") {
                try {
                    val pubConn = (URL("https://api.github.com/users/$ghLogin/repos?sort=updated&per_page=30").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("Accept", "application/vnd.github+json")
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    if (pubConn.responseCode in 200..299) {
                        val arr = org.json.JSONArray(BufferedReader(InputStreamReader(pubConn.inputStream)).readText())
                        val parsed = mutableListOf<GitHubRepository>()
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let { parsed.add(GitHubRepository.fromJson(it)) }
                        }
                        repos = parsed
                    }
                } catch (_: Exception) { }
            }


            if (repos.isNotEmpty()) {
                (URL("$baseUrl/rest/v1/github_repositories?user_id=eq.$uid").openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    setRequestProperty("apikey", anonKey)
                    setRequestProperty("Authorization", "Bearer $jwt")
                    responseCode
                }
                val batch = org.json.JSONArray()
                repos.forEachIndexed { idx, r ->
                    batch.put(JSONObject().apply {
                        put("user_id", uid)
                        put("installation_id", installationId)
                        put("github_repo_id", r.id)
                        put("full_name", r.fullName)
                        put("name", r.name)
                        put("owner", r.fullName.substringBefore("/", ghLogin))
                        put("default_branch", r.defaultBranch)
                        put("private", r.isPrivate)
                        put("is_selected", idx == 0)
                        put("is_active", true)
                        put("html_url", r.htmlUrl ?: "")
                    })
                }
                (URL("$baseUrl/rest/v1/github_repositories").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("apikey", anonKey)
                    setRequestProperty("Authorization", "Bearer $jwt")
                    setRequestProperty("Content-Type", "application/json")
                    outputStream.use { it.write(batch.toString().toByteArray()) }
                    responseCode
                }
            }

            Result.success(true)
        } catch (e: Exception) {
            Log.e(TAG, "saveInstallationToSupabase error", e)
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

    /**
     * Generates an Ed25519 SSH keypair via Vercel, registers the public key on GitHub,
     * and stores the keypair in Supabase `github_ssh_keys` for the authenticated user.
     */
    suspend fun setupGitHubSshKey(title: String = "ALONE Cloud Engine"): Result<String> = withContext(Dispatchers.IO) {
        try {
            val uid = authManager.getCurrentUser()?.id ?: return@withContext Result.failure(Exception("Not authenticated"))
            val ghToken = authManager.getGithubProviderToken()
                ?: return@withContext Result.failure(Exception("GitHub OAuth token missing"))

            val bearer = authManager.getAccessToken() ?: authManager.anonKey
            val url = URL("$DEFAULT_BACKEND_URL/v1/cloud/github/ssh-key/setup")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $bearer")
            }
            val payload = JSONObject().apply {
                put("github_token", ghToken)
                put("title", title)
                put("user_id", uid)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respStr = BufferedReader(InputStreamReader(stream)).readText()
            if (code !in 200..299) {
                return@withContext Result.failure(Exception("SSH key setup failed ($code): $respStr"))
            }

            val respJson = JSONObject(respStr)
            val keyId = respJson.optLong("key_id", 0L)
            val pubKey = respJson.optString("public_key", "")
            val privKey = respJson.optString("private_key", "")
            val savedToDb = respJson.optBoolean("saved_to_db", false)

            if (!savedToDb) {
                val baseUrl = authManager.supabaseUrl
                val anonKey = authManager.anonKey
                val dbConn = (URL("$baseUrl/rest/v1/github_ssh_keys?on_conflict=user_id,key_id").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("apikey", anonKey)
                    setRequestProperty("Authorization", "Bearer $bearer")
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Prefer", "resolution=merge-duplicates")
                }
                val dbBody = JSONObject().apply {
                    put("user_id", uid)
                    put("key_id", keyId)
                    put("title", title)
                    put("public_key", pubKey)
                    put("private_key", privKey)
                    put("is_active", true)
                }
                dbConn.outputStream.use { it.write(dbBody.toString().toByteArray()) }
                val dbCode = dbConn.responseCode
                if (dbCode !in 200..299) {
                    val errText = dbConn.errorStream?.bufferedReader()?.readText() ?: ""
                    return@withContext Result.failure(Exception("Failed to save SSH key to Supabase ($dbCode): $errText"))
                }
            }

            Result.success(pubKey)
        } catch (e: Exception) {
            Log.e(TAG, "setupGitHubSshKey error", e)
            Result.failure(e)
        }
    }

    /**
     * Checks Supabase `github_ssh_keys` for an active SSH key belonging to the current user.
     */
    suspend fun getGitHubSshKeyStatus(): String? = withContext(Dispatchers.IO) {
        try {
            val uid = authManager.getCurrentUser()?.id ?: return@withContext null
            val baseUrl = authManager.supabaseUrl
            val anonKey = authManager.anonKey
            val bearer = authManager.getAccessToken() ?: anonKey
            val url = URL("$baseUrl/rest/v1/github_ssh_keys?user_id=eq.$uid&is_active=eq.true&select=key_id,title&limit=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $bearer")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val resp = BufferedReader(InputStreamReader(conn.inputStream)).readText()
            val arr = org.json.JSONArray(resp)
            if (arr.length() == 0) return@withContext null
            val row = arr.getJSONObject(0)
            val title = row.optString("title", "ALONE Cloud Engine")
            val keyId = row.optLong("key_id", 0L)
            "✓ SSH Key Active: $title (ID: $keyId)"
        } catch (e: Exception) {
            Log.w(TAG, "getGitHubSshKeyStatus error: ${e.message}")
            null
        }
    }
}
