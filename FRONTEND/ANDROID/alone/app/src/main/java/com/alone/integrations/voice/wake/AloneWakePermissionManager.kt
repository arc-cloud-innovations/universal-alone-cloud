package com.alone.integrations.voice.wake

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * Handles runtime checks and lifecycle auditing for microphone permissions
 * without side-effects or leaking audio streams.
 */
open class AloneWakePermissionManager(private val context: Context?) {

    open val hasMicrophonePermission: Boolean
        get() {
            if (context == null) return true // Test / mock environment
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun checkAndAuditPermission(): AloneWakeError? {
        return if (!hasMicrophonePermission) {
            AloneWakeError.PermissionDenied()
        } else {
            null
        }
    }
}
