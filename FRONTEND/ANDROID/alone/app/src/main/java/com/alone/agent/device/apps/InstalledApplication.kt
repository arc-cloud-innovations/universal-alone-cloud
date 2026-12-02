package com.alone.agent.device.apps

enum class ApplicationCategory {
    SYSTEM_APPLICATION,
    USER_APPLICATION
}

enum class ApplicationVisibility {
    VISIBLE_APPLICATION,
    LAUNCHABLE_APPLICATION
}

/**
 * 15.3 Installed application model distinguishing visibility, launchability, and system vs user.
 */
data class InstalledApplication(
    val packageName: String,
    val label: String,
    val category: ApplicationCategory,
    val visibility: ApplicationVisibility,
    val isLaunchable: Boolean,
    val versionName: String? = null,
    val versionCode: Long = 0L,
    val installedTimeMs: Long = 0L,
    val updatedTimeMs: Long = 0L
)
