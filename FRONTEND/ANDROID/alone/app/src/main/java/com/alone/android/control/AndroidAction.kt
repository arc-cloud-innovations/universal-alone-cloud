package com.alone.android.control

import java.util.UUID

/**
 * Normalized Android Action model for execution via the AndroidCapabilityRouter.
 */
data class AndroidAction(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val target: String? = null,
    val parameters: Map<String, Any?> = emptyMap(),
    val preferredCapability: AndroidCapability? = null,
    val risk: AndroidActionRisk = AndroidActionRisk.LOW_RISK,
    val targetPackage: String? = null,
    val timeoutMs: Long = 5000L
)
