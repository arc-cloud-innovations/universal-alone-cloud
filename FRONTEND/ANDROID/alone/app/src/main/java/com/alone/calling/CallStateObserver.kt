package com.alone.calling

import android.content.Context
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Observes Android telephony and call lifecycle state.
 * Emits verified transitions across DIALING, RINGING, CONNECTING, ACTIVE, and DISCONNECTED.
 */
class CallStateObserver(private val context: Context) {

    companion object {
        private const val TAG = "CallStateObserver"
    }

    private val _callEvents = MutableSharedFlow<CallEvent>(extraBufferCapacity = 64)
    val callEvents: SharedFlow<CallEvent> = _callEvents.asSharedFlow()

    @Volatile
    private var activeCallId: String? = null

    @Volatile
    private var currentContactName: String? = null

    @Volatile
    private var currentPhoneNumber: String? = null

    @Volatile
    private var currentState: CallState = CallState.IDLE

    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private var telephonyCallback: Any? = null
    private var phoneStateListener: PhoneStateListener? = null

    init {
        registerListener()
    }

    fun startTrackingCall(callId: String, contactName: String?, phoneNumber: String?) {
        activeCallId = callId
        currentContactName = contactName
        currentPhoneNumber = phoneNumber
        updateState(CallState.DIALING, verified = true)
    }

    fun stopTracking() {
        activeCallId = null
        currentContactName = null
        currentPhoneNumber = null
        currentState = CallState.IDLE
    }

    fun getCurrentVerification(): CallVerification {
        return CallVerification(
            callId = activeCallId,
            state = currentState,
            number = currentPhoneNumber,
            contactName = currentContactName,
            verified = currentState != CallState.UNKNOWN && currentState != CallState.IDLE,
            timestamp = System.currentTimeMillis()
        )
    }

    /**
     * Manually update verified state (used by Telecom callbacks or verified state updates).
     */
    fun updateState(newState: CallState, reason: String? = null, verified: Boolean = true) {
        val callId = activeCallId
        currentState = newState
        val event = CallEvent(
            callId = callId,
            state = newState,
            contactName = currentContactName,
            phoneNumber = currentPhoneNumber,
            timestamp = System.currentTimeMillis(),
            reason = reason,
            verified = verified
        )
        _callEvents.tryEmit(event)
        Log.i(TAG, "CallState transition: $newState (callId: $callId, verified: $verified, reason: $reason)")
    }

    private fun registerListener() {
        val tm = telephonyManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        handleTelephonyState(state)
                    }
                }
                telephonyCallback = callback
                tm.registerTelephonyCallback(context.mainExecutor, callback)
            } else {
                @Suppress("DEPRECATION")
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        handleTelephonyState(state)
                    }
                }
                phoneStateListener = listener
                @Suppress("DEPRECATION")
                tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error registering telephony listener: ${e.message}", e)
        }
    }

    private fun handleTelephonyState(telephonyState: Int) {
        if (activeCallId == null) return

        when (telephonyState) {
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                // If we were dialing or preparing, an offhook state indicates the call is progressing
                if (currentState == CallState.DIALING || currentState == CallState.PREPARING_CALL) {
                    updateState(CallState.CONNECTING, verified = true)
                }
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                // Previous call was active/dialing/connecting and is now idle -> disconnected
                if (currentState != CallState.IDLE && currentState != CallState.DISCONNECTED && currentState != CallState.FAILED) {
                    updateState(CallState.DISCONNECTED, reason = "ended", verified = true)
                }
            }
            TelephonyManager.CALL_STATE_RINGING -> {
                // Remote or incoming ringing state
                if (currentState == CallState.DIALING || currentState == CallState.CONNECTING) {
                    updateState(CallState.RINGING, verified = true)
                }
            }
        }
    }

    fun unregisterListener() {
        val tm = telephonyManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (telephonyCallback as? TelephonyCallback)?.let {
                    tm.unregisterTelephonyCallback(it)
                }
            } else {
                @Suppress("DEPRECATION")
                phoneStateListener?.let {
                    tm.listen(it, PhoneStateListener.LISTEN_NONE)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error unregistering telephony listener: ${e.message}", e)
        }
    }
}
