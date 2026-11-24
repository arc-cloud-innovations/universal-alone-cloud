package com.alone.android.control

/**
 * Result model for actions executed by AndroidCapabilityRouter.
 */
data class AndroidActionResult(
    val actionId: String,
    val success: Boolean,
    val capabilityUsed: AndroidCapability,
    val observed: Boolean = false,
    val verified: Boolean = false,
    val message: String = "",
    val data: Map<String, Any?> = emptyMap(),
    val failureReason: String? = null
) {
    companion object {
        fun success(
            actionId: String,
            capability: AndroidCapability,
            message: String,
            data: Map<String, Any?> = emptyMap(),
            verified: Boolean = true
        ): AndroidActionResult = AndroidActionResult(
            actionId = actionId,
            success = true,
            capabilityUsed = capability,
            observed = true,
            verified = verified,
            message = message,
            data = data
        )

        fun failure(
            actionId: String,
            capability: AndroidCapability,
            message: String,
            failureReason: String? = null
        ): AndroidActionResult = AndroidActionResult(
            actionId = actionId,
            success = false,
            capabilityUsed = capability,
            observed = false,
            verified = false,
            message = message,
            failureReason = failureReason ?: message
        )

        fun blocked(
            actionId: String,
            reason: String
        ): AndroidActionResult = AndroidActionResult(
            actionId = actionId,
            success = false,
            capabilityUsed = AndroidCapability.NONE,
            observed = false,
            verified = false,
            message = reason,
            failureReason = "ACTION_BLOCKED: $reason"
        )
    }
}
