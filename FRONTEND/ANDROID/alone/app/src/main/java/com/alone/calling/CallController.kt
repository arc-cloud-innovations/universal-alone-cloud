package com.alone.calling

import android.content.Context
import android.util.Log
import com.alone.voice.VoiceManager
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

data class CallExecutionResult(
    val success: Boolean,
    val callId: String?,
    val contactName: String?,
    val phoneNumber: String?,
    val state: CallState,
    val verified: Boolean,
    val message: String,
    val requiresClarification: Boolean = false,
    val clarificationPrompt: String? = null,
    val clarificationOptions: List<String> = emptyList()
)

/**
 * Primary coordinator for the ALONE + STONE calling architecture.
 * Interprets call requests, resolves contacts deterministically, enforces permission
 * and direct-call authorization checks, and orchestrates call state transitions.
 */
class CallController(
    private val context: Context,
    val contactResolver: CallContactResolver = CallContactResolver(context),
    val outgoingCallManager: OutgoingCallManager = OutgoingCallManager(context),
    val callStateObserver: CallStateObserver = CallStateObserver(context)
) {

    companion object {
        private const val TAG = "CallController"

        @Volatile
        private var instance: CallController? = null

        fun getInstance(context: Context): CallController {
            return instance ?: synchronized(this) {
                instance ?: CallController(context.applicationContext).also { instance = it }
            }
        }
    }

    val callEvents: SharedFlow<CallEvent> get() = callStateObserver.callEvents

    init {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob()).launch {
            callEvents.collect { event ->
                handleStateTransition(event)
            }
        }
    }

    private fun handleStateTransition(event: CallEvent) {
        when (event.state) {
            CallState.RINGING -> {
                speakVoice(CallVoiceResponse.forRinging(event.contactName))
            }
            CallState.ACTIVE -> {
                speakVoice(CallVoiceResponse.forConnected())
            }
            CallState.DISCONNECTED -> {
                speakVoice(CallVoiceResponse.forDisconnected(event.contactName, event.reason))
                callStateObserver.stopTracking()
            }
            CallState.FAILED -> {
                callStateObserver.stopTracking()
            }
            else -> {
                // DIALING is spoken when the command is accepted in handleCallRequest
            }
        }
    }

    /**
     * Executes contact call request with verified state tracking and deterministic resolution.
     */
    fun handleCallRequest(
        contactName: String,
        mode: CallMode = CallMode.DIRECT_CALL,
        explicitPhoneNumber: String? = null
    ): CallExecutionResult {
        Log.i(TAG, "Handling call request for '$contactName' (mode=$mode, explicitPhone=$explicitPhoneNumber)")

        callStateObserver.updateState(CallState.RESOLVING_CONTACT, verified = true)

        // 1. Resolve contact and phone number
        val resolution = contactResolver.resolve(contactName, explicitPhoneNumber)

        when (resolution) {
            is ContactResolutionResult.PermissionRequired -> {
                callStateObserver.updateState(CallState.FAILED, reason = "contacts_permission_denied", verified = true)
                val msg = CallVoiceResponse.forFailure("contacts_permission_denied")
                speakVoice(msg)
                return CallExecutionResult(
                    success = false,
                    callId = null,
                    contactName = contactName,
                    phoneNumber = null,
                    state = CallState.FAILED,
                    verified = true,
                    message = msg
                )
            }

            is ContactResolutionResult.NotFound -> {
                callStateObserver.updateState(CallState.FAILED, reason = "not_found", verified = true)
                val msg = CallVoiceResponse.forContactNotFound()
                speakVoice(msg)
                return CallExecutionResult(
                    success = false,
                    callId = null,
                    contactName = contactName,
                    phoneNumber = null,
                    state = CallState.FAILED,
                    verified = true,
                    message = msg
                )
            }

            is ContactResolutionResult.MultipleContacts -> {
                callStateObserver.updateState(CallState.IDLE, reason = "ambiguous_contact", verified = true)
                val msg = CallVoiceResponse.forMultipleContacts(contactName)
                speakVoice(msg)
                return CallExecutionResult(
                    success = false,
                    callId = null,
                    contactName = contactName,
                    phoneNumber = null,
                    state = CallState.IDLE,
                    verified = true,
                    message = msg,
                    requiresClarification = true,
                    clarificationPrompt = msg,
                    clarificationOptions = resolution.candidates.map { it.displayName }
                )
            }

            is ContactResolutionResult.MultiplePhoneNumbers -> {
                callStateObserver.updateState(CallState.IDLE, reason = "ambiguous_number", verified = true)
                val msg = CallVoiceResponse.forMultiplePhoneNumbers()
                speakVoice(msg)
                return CallExecutionResult(
                    success = false,
                    callId = null,
                    contactName = resolution.contact.displayName,
                    phoneNumber = null,
                    state = CallState.IDLE,
                    verified = true,
                    message = msg,
                    requiresClarification = true,
                    clarificationPrompt = msg,
                    clarificationOptions = resolution.numbers
                )
            }

            is ContactResolutionResult.Resolved -> {
                val resolvedContact = resolution.contact
                val selectedNumber = resolution.phoneNumber

                // If mode is just OPEN_PHONE (non-direct call, e.g. "open phone and find...")
                if (mode == CallMode.OPEN_PHONE) {
                    val result = outgoingCallManager.initiateCall(
                        contactName = resolvedContact.displayName,
                        phoneNumber = selectedNumber,
                        mode = CallMode.OPEN_PHONE
                    )
                    val msg = "Opening phone for ${resolvedContact.displayName}."
                    speakVoice(msg)
                    return CallExecutionResult(
                        success = result.success,
                        callId = result.callId,
                        contactName = resolvedContact.displayName,
                        phoneNumber = selectedNumber,
                        state = result.state,
                        verified = true,
                        message = msg
                    )
                }

                // 2. Direct Call / Open Phone & Call
                val outgoingResult = outgoingCallManager.initiateCall(
                    contactName = resolvedContact.displayName,
                    phoneNumber = selectedNumber,
                    mode = mode
                )

                if (outgoingResult.success) {
                    val msg = CallVoiceResponse.forInitiated(resolvedContact.displayName)
                    speakVoice(msg)
                    return CallExecutionResult(
                        success = true,
                        callId = outgoingResult.callId,
                        contactName = resolvedContact.displayName,
                        phoneNumber = selectedNumber,
                        state = CallState.DIALING,
                        verified = true,
                        message = msg
                    )
                } else {
                    val msg = CallVoiceResponse.forFailure(outgoingResult.error)
                    speakVoice(msg)
                    return CallExecutionResult(
                        success = false,
                        callId = outgoingResult.callId,
                        contactName = resolvedContact.displayName,
                        phoneNumber = selectedNumber,
                        state = CallState.FAILED,
                        verified = true,
                        message = msg
                    )
                }
            }
        }
    }

    private fun speakVoice(text: String) {
        try {
            VoiceManager.getInstance(context).speak(text)
        } catch (e: Exception) {
            Log.w(TAG, "Voice response exception: ${e.message}")
        }
    }
}
