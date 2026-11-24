package com.alone.agent.device.model

/**
 * PHASE 15.22 Truthfulness Boundary:
 * Every collector must return an explicit result state.
 * Never convert:
 * - unknown -> false
 * - unavailable -> 0
 * - permission denied -> success
 * - limited visibility -> complete
 */
enum class DataStatus {
    SUCCESS,
    NOT_AVAILABLE,
    LIMITED,
    PERMISSION_REQUIRED,
    FAILED,
    UNKNOWN
}

/**
 * Standard data carrier wrapping collected values with truthfulness metadata.
 */
data class DataResult<T>(
    val data: T?,
    val status: DataStatus,
    val reason: String? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        fun <T> success(data: T): DataResult<T> =
            DataResult(data = data, status = DataStatus.SUCCESS)

        fun <T> notAvailable(reason: String): DataResult<T> =
            DataResult(data = null, status = DataStatus.NOT_AVAILABLE, reason = reason)

        fun <T> limited(data: T?, reason: String): DataResult<T> =
            DataResult(data = data, status = DataStatus.LIMITED, reason = reason)

        fun <T> permissionRequired(reason: String): DataResult<T> =
            DataResult(data = null, status = DataStatus.PERMISSION_REQUIRED, reason = reason)

        fun <T> failed(reason: String): DataResult<T> =
            DataResult(data = null, status = DataStatus.FAILED, reason = reason)

        fun <T> unknown(reason: String): DataResult<T> =
            DataResult(data = null, status = DataStatus.UNKNOWN, reason = reason)
    }
}
