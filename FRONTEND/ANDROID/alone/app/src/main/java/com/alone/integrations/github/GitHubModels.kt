package com.alone.integrations.github

import org.json.JSONObject

data class GitHubRepository(
    val id: Long,
    val name: String,
    val fullName: String,
    val isPrivate: Boolean = false,
    val defaultBranch: String = "main",
    val htmlUrl: String? = null
) {
    companion object {
        fun fromJson(obj: JSONObject): GitHubRepository {
            return GitHubRepository(
                id = obj.optLong("id", 0L),
                name = obj.optString("name", ""),
                fullName = obj.optString("full_name", ""),
                isPrivate = obj.optBoolean("private", obj.optBoolean("is_private", false)),
                defaultBranch = obj.optString("default_branch", "main"),
                htmlUrl = obj.optString("html_url", null)
            )
        }
    }
}

data class GitHubInstallation(
    val id: String?,
    val installationId: Long,
    val accountId: Long,
    val accountLogin: String,
    val accountType: String = "User",
    val repositorySelection: String = "selected",
    val repositoryCount: Int = 0,
    val repositories: List<GitHubRepository> = emptyList(),
    val permissions: Map<String, String> = emptyMap(),
    val status: String = "ACTIVE",
    val installedAt: String? = null,
    val lastVerifiedAt: String? = null
) {
    companion object {
        fun fromJson(obj: JSONObject): GitHubInstallation {
            val reposArray = obj.optJSONArray("repositories")
            val reposList = mutableListOf<GitHubRepository>()
            if (reposArray != null) {
                for (i in 0 until reposArray.length()) {
                    val rObj = reposArray.optJSONObject(i)
                    if (rObj != null) {
                        reposList.add(GitHubRepository.fromJson(rObj))
                    }
                }
            }

            val permMap = mutableMapOf<String, String>()
            val permObj = obj.optJSONObject("permissions")
            if (permObj != null) {
                val keys = permObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    permMap[k] = permObj.optString(k, "read")
                }
            }

            return GitHubInstallation(
                id = obj.optString("id", null),
                installationId = obj.optLong("installation_id", 0L),
                accountId = obj.optLong("account_id", 0L),
                accountLogin = obj.optString("account_login", "unknown"),
                accountType = obj.optString("account_type", "User"),
                repositorySelection = obj.optString("repository_selection", "selected"),
                repositoryCount = obj.optInt("repository_count", reposList.size),
                repositories = reposList,
                permissions = permMap,
                status = obj.optString("status", "ACTIVE"),
                installedAt = obj.optString("installed_at", null),
                lastVerifiedAt = obj.optString("last_verified_at", null)
            )
        }
    }
}

data class GitHubUserProfile(
    val uid: String,
    val email: String,
    val fullName: String,
    val avatarUrl: String? = null,
    val githubUsername: String? = null,
    val githubUserId: Long? = null,
    val oauthStatus: String = "AUTHENTICATED"
) {
    companion object {
        fun fromJson(obj: JSONObject): GitHubUserProfile {
            return GitHubUserProfile(
                uid = obj.optString("uid", ""),
                email = obj.optString("email", ""),
                fullName = obj.optString("full_name", ""),
                avatarUrl = obj.optString("avatar_url", null),
                githubUsername = obj.optString("github_username", null),
                githubUserId = if (obj.has("github_user_id")) obj.optLong("github_user_id") else null,
                oauthStatus = obj.optString("oauth_status", "AUTHENTICATED")
            )
        }
    }
}

data class GitHubAuthorizationStatus(
    val isAuthenticated: Boolean,
    val userId: String?,
    val hasInstallation: Boolean,
    val installations: List<GitHubInstallation>,
    val totalRepositories: Int,
    val userProfile: GitHubUserProfile? = null
)

data class UserRAGMemoryItem(
    val id: String,
    val userId: String,
    val category: String,
    val title: String,
    val content: String,
    val similarity: Double,
    val createdAt: String
) {
    companion object {
        fun fromJson(obj: JSONObject): UserRAGMemoryItem {
            return UserRAGMemoryItem(
                id = obj.optString("id", ""),
                userId = obj.optString("user_id", ""),
                category = obj.optString("category", "USER_DATA"),
                title = obj.optString("title", "Memory"),
                content = obj.optString("content", ""),
                similarity = obj.optDouble("similarity", 0.0),
                createdAt = obj.optString("created_at", "")
            )
        }
    }
}
