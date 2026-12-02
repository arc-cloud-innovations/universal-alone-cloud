package com.alone.calling

/**
 * Verified call status derived directly from observed Android Telecom/Telephony state.
 */
data class CallVerification(
    val callId: String?,
    val state: CallState,
    val number: String?,
    val contactName: String?,
    val verified: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val reason: String? = null
)
