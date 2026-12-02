package com.alone.assistant

/**
 * Central event bus for ALONE System Voice Assistant.
 * Connects VoiceInteractionService, Speech, Mistral Brain, Tools, Screen, TTS, and Liquid UI.
 */
sealed class AssistantEvent {
    object SystemReady : AssistantEvent()
    data class WakeWordDetected(val keyword: String = "Hey ALONE") : AssistantEvent()
    object ActivationStarted : AssistantEvent()
    object ListeningStarted : AssistantEvent()
    data class PartialSpeech(val text: String) : AssistantEvent()
    data class UserCommand(val text: String) : AssistantEvent()
    object ThinkingStarted : AssistantEvent()
    data class ToolStarted(val tool: String) : AssistantEvent()
    data class ToolCompleted(val tool: String, val success: Boolean, val message: String = "") : AssistantEvent()
    object VerificationStarted : AssistantEvent()
    data class VerificationCompleted(val passed: Boolean) : AssistantEvent()
    data class ResponseStarted(val responseText: String) : AssistantEvent()
    object ResponseCompleted : AssistantEvent()
    data class AssistantResultAvailable(val result: com.alone.assistant.results.AssistantResult) : AssistantEvent()
    data class ConfirmationRequested(val action: String, val prompt: String) : AssistantEvent()
    object Timeout : AssistantEvent()
    data class AssistantError(val error: String) : AssistantEvent()
    data class ControllingFeaturesIdentified(val features: List<com.alone.control.features.ControlFeatureTarget>) : AssistantEvent()
    data class PageNavigated(val newFeatures: List<com.alone.control.features.ControlFeatureTarget>) : AssistantEvent()
    object SessionDismissed : AssistantEvent()
    data class AudioLevelChanged(val rms: Float, val isTts: Boolean = false) : AssistantEvent()
}
