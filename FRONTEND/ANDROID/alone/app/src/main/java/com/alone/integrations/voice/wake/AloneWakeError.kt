package com.alone.integrations.voice.wake

/**
 * Standardized errors for the ALONE Wake Controller subsystem.
 */
sealed class AloneWakeError(val message: String, val cause: Throwable? = null) {
    class PermissionDenied(msg: String = "RECORD_AUDIO permission was denied or missing") : AloneWakeError(msg)
    class PermissionRevoked(msg: String = "RECORD_AUDIO permission was revoked at runtime") : AloneWakeError(msg)
    class MicrophoneBusy(msg: String = "Microphone is currently held by another audio process") : AloneWakeError(msg)
    class HardwareUnavailable(msg: String = "Hardware low-power hotword DSP is not supported on this device") : AloneWakeError(msg)
    class SessionCollision(msg: String = "Another voice session or activation is already active") : AloneWakeError(msg)
    class InitializationFailed(msg: String, cause: Throwable? = null) : AloneWakeError(msg, cause)
    class InternalError(msg: String, cause: Throwable? = null) : AloneWakeError(msg, cause)
}
