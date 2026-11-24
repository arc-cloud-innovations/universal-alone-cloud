package com.alone.agent.app

/**
 * 15.11 Screen Reading Boundary
 * Sanitized UI model containing strictly the minimum information needed for an intent.
 * Never includes passwords, hidden tokens, private messages, or raw screen bitmaps.
 */
data class ScreenContext(
    val packageName: String,
    val screen: String,
    val visibleControls: List<String>
)
