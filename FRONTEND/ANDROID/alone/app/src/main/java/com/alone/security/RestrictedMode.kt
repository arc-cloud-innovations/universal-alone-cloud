package com.alone.security

/**
 * Operating mode of ALONE when interacting with Android.
 */
enum class RestrictedMode {
    NORMAL,
    SENSITIVE_APP,
    SCREEN_PROTECTED,
    ACTION_BLOCKED,
    USER_CONFIRMATION_REQUIRED
}
