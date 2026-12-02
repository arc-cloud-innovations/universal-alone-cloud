package com.alone.calling

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import androidx.annotation.RequiresApi

/**
 * Truecaller-style background CallScreeningService (API 29+).
 * Intercepts incoming calls BEFORE they reach the device UI, resolves caller identity,
 * and starts AloneCallAssistantService to announce the caller and listen for user permission.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class AloneCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val direction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            callDetails.callDirection
        } else {
            Call.Details.DIRECTION_INCOMING
        }

        // Always allow the call to proceed normally to the system dialer (never block silently)
        respondToCall(callDetails, CallResponse.Builder().build())

        if (direction != Call.Details.DIRECTION_INCOMING) return

        val phoneNumber = callDetails.handle?.schemeSpecificPart
        Log.i("AloneCallScreening", "Pre-screened incoming call before display: $phoneNumber")
        CallNotificationManager.onIncomingCallRinging(applicationContext, phoneNumber)
    }
}

