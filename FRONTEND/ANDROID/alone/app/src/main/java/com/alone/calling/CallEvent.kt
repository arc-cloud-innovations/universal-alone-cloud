package com.alone.calling

/**
 * Event emitted across the call lifecycle pipeline.
 */
data class CallEvent(
    val callId: String?,
    val state: CallState,
    val contactName: String?,
    val phoneNumber: String?,
    val timestamp: Long = System.currentTimeMillis(),
    val reason: String? = null,
    val verified: Boolean = false
)
