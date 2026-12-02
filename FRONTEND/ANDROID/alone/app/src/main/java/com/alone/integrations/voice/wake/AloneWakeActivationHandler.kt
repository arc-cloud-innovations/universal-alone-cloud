package com.alone.integrations.voice.wake

/**
 * Interface for consuming accepted wake activations and errors.
 */
interface AloneWakeActivationHandler {
    fun onWakeActivated(activation: AloneWakeActivation)
    fun onSessionCompleted()
    fun onWakeError(error: AloneWakeError)
}
