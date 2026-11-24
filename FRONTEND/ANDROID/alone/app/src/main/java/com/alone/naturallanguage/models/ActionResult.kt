package com.alone.naturallanguage.models

/**
 * Detailed result of executing an individual action or multi-step plan.
 */
data class ActionResult(
    val success: Boolean,
    val toolName: String = "",
    val action: String = toolName,
    val message: String? = null,
    val targetPackage: String? = null,
    val data: Map<String, Any?> = emptyMap(),
    val errorType: String? = null,
    val errorMessage: String? = null,
    val errorReason: String? = errorMessage ?: message,
    val timestamp: Long = System.currentTimeMillis(),
    val isVerified: Boolean = success
) {
    companion object {
        fun success(
            action: String,
            message: String,
            targetPackage: String? = null,
            data: Any? = null
        ): ActionResult {
            val dataMap = when (data) {
                is Map<*, *> -> @Suppress("UNCHECKED_CAST") (data as Map<String, Any?>)
                null -> emptyMap()
                else -> mapOf("value" to data)
            }
            return ActionResult(
                success = true,
                toolName = action,
                action = action,
                message = message,
                targetPackage = targetPackage,
                data = dataMap,
                isVerified = true
            )
        }

        fun failure(
            action: String,
            errorReason: String,
            errorType: String? = null,
            message: String? = errorReason
        ) = ActionResult(
            success = false,
            toolName = action,
            action = action,
            message = message,
            errorMessage = errorReason,
            errorType = errorType,
            errorReason = errorReason,
            isVerified = false
        )
    }
}
