package com.alone.calling

import android.content.Context
import android.util.Log

data class OutgoingCallResult(
    val success: Boolean,
    val callId: String,
    val state: CallState,
    val contactName: String?,
    val phoneNumber: String?,
    val error: String? = null
)

/**
 * Manages the preparation and invocation of outgoing phone calls.
 * Emits initial DIALING state only when the platform accepts the call.
 * Never reports ACTIVE prematurely.
 */
class OutgoingCallManager(
    private val context: Context,
    private val telecomRouter: TelecomRouter = TelecomRouter(context),
    private val callStateObserver: CallStateObserver = CallStateObserver(context)
) {

    companion object {
        private const val TAG = "OutgoingCallManager"
    }

    fun initiateCall(
        contactName: String?,
        phoneNumber: String,
        mode: CallMode
    ): OutgoingCallResult {
        Log.i(TAG, "Initiating call to '$contactName' ($phoneNumber) in mode $mode")

        val cleanNumber = PhoneNumberResolver.cleanPhoneNumber(phoneNumber)
        if (!PhoneNumberResolver.isValidPhoneNumber(cleanNumber)) {
            callStateObserver.updateState(CallState.FAILED, reason = "invalid_phone_number", verified = true)
            return OutgoingCallResult(
                success = false,
                callId = "",
                state = CallState.FAILED,
                contactName = contactName,
                phoneNumber = phoneNumber,
                error = "invalid_phone_number"
            )
        }

        return when (mode) {
            CallMode.OPEN_PHONE -> {
                val launchResult = telecomRouter.openDialer(cleanNumber)
                OutgoingCallResult(
                    success = launchResult.success,
                    callId = launchResult.callId,
                    state = if (launchResult.success) CallState.IDLE else CallState.FAILED,
                    contactName = contactName,
                    phoneNumber = cleanNumber,
                    error = launchResult.error
                )
            }
            CallMode.DIRECT_CALL, CallMode.OPEN_PHONE_AND_CALL -> {
                callStateObserver.updateState(CallState.PREPARING_CALL, verified = true)

                val launchResult = telecomRouter.placeDirectCall(cleanNumber)
                if (launchResult.success) {
                    callStateObserver.startTrackingCall(
                        callId = launchResult.callId,
                        contactName = contactName,
                        phoneNumber = cleanNumber
                    )
                    OutgoingCallResult(
                        success = true,
                        callId = launchResult.callId,
                        state = CallState.DIALING,
                        contactName = contactName,
                        phoneNumber = cleanNumber
                    )
                } else {
                    callStateObserver.updateState(CallState.FAILED, reason = launchResult.error, verified = true)
                    OutgoingCallResult(
                        success = false,
                        callId = launchResult.callId,
                        state = CallState.FAILED,
                        contactName = contactName,
                        phoneNumber = cleanNumber,
                        error = launchResult.error
                    )
                }
            }
        }
    }
}
