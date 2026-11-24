package com.alone.calling

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.UUID

data class TelecomLaunchResult(
    val success: Boolean,
    val callId: String,
    val error: String? = null
)

/**
 * TelecomRouter invokes native Android Telephony and Telecom APIs.
 * Strictly adheres to platform guidelines: does NOT use AccessibilityService to simulate clicks on phone UI.
 */
class TelecomRouter(private val context: Context) {

    companion object {
        private const val TAG = "TelecomRouter"
    }

    fun hasCallPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Opens dialer / phone app without placing a call.
     */
    fun openDialer(phoneNumber: String? = null): TelecomLaunchResult {
        return try {
            val callId = UUID.randomUUID().toString()
            val intent = if (!phoneNumber.isNullOrBlank()) {
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phoneNumber.trim()}"))
            } else {
                Intent(Intent.ACTION_DIAL)
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            TelecomLaunchResult(success = true, callId = callId)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open dialer: ${e.message}", e)
            TelecomLaunchResult(success = false, callId = "", error = e.message)
        }
    }

    /**
     * Initiates a direct call via TelecomManager or ACTION_CALL.
     */
    @SuppressLint("MissingPermission")
    fun placeDirectCall(phoneNumber: String): TelecomLaunchResult {
        val cleanNumber = PhoneNumberResolver.cleanPhoneNumber(phoneNumber)
        if (!PhoneNumberResolver.isValidPhoneNumber(cleanNumber)) {
            return TelecomLaunchResult(success = false, callId = "", error = "invalid_phone_number")
        }

        if (!hasCallPermission()) {
            Log.w(TAG, "CALL_PHONE permission not granted, opening dialer as fallback")
            val dialResult = openDialer(cleanNumber)
            return TelecomLaunchResult(
                success = false,
                callId = dialResult.callId,
                error = "permission_denied"
            )
        }

        val callId = UUID.randomUUID().toString()
        val uri = Uri.parse("tel:$cleanNumber")

        // 1. Direct call via Intent.ACTION_CALL (immediately initiates outgoing call without waiting on dialpad)
        try {
            val callIntent = Intent(Intent.ACTION_CALL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(callIntent)
            Log.i(TAG, "Direct call placed via Intent.ACTION_CALL (callId: $callId)")
            return TelecomLaunchResult(success = true, callId = callId)
        } catch (e: SecurityException) {
            Log.w(TAG, "ACTION_CALL security exception: ${e.message}, trying TelecomManager fallback")
        } catch (e: Exception) {
            Log.w(TAG, "ACTION_CALL error: ${e.message}, trying TelecomManager fallback")
        }

        // 2. Fallback to TelecomManager.placeCall on API 23+
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        if (telecomManager != null) {
            try {
                val extras = Bundle().apply {
                    putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, false)
                }
                telecomManager.placeCall(uri, extras)
                Log.i(TAG, "Direct call placed via TelecomManager (callId: $callId)")
                return TelecomLaunchResult(success = true, callId = callId)
            } catch (e: Exception) {
                Log.e(TAG, "TelecomManager placeCall error: ${e.message}")
            }
        }

        return TelecomLaunchResult(success = false, callId = "", error = "call_initiation_failed")
    }
}
