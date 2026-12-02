package com.alone.integrations.voice.wake

/**
 * Configuration options for ALONE Wake Detection.
 */
data class AloneWakeConfig(
    val primaryWakeWord: String = "ALONE",
    val secondaryWakeWords: List<String> = listOf("Hey ALONE", "ALONE Assistant"),
    val isEnabled: Boolean = true,
    val sensitivity: Float = 0.75f,
    val enableScreenOnOnly: Boolean = true,
    val debounceWindowMs: Long = 1500L,
    val sessionTimeoutMs: Long = 10000L
)
