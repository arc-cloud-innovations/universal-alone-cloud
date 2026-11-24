package com.alone.android.control

/**
 * Android device execution capabilities prioritized in order:
 * SYSTEM_API -> INTENT -> SPECIALIZED_ANDROID_API -> NOTIFICATION -> MEDIA -> ACCESSIBILITY -> VISION -> NONE
 *
 * Accessibility is strictly a fallback capability, never the default.
 */
enum class AndroidCapability {
    SYSTEM_API,
    INTENT,
    SPECIALIZED_ANDROID_API,
    NOTIFICATION,
    MEDIA,
    ACCESSIBILITY,
    VISION,
    NONE
}
