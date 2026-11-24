package com.alone.assistant

import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.util.Log

/**
 * System-level Voice Interaction Service.
 *
 * Responsibilities:
 * - Act as ALONE's system voice-interaction entry point.
 * - Remain lightweight (no heavy AI inference or UI rendering).
 * - Initialize wake-word subsystem.
 * - Detect when ALONE becomes active voice assistant.
 * - Coordinate session display via AloneVoiceInteractionSessionService.
 * - Safely release microphone resources on shutdown.
 */
class AloneVoiceInteractionService : VoiceInteractionService() {

    companion object {
        private const val TAG = "ALONE/VoiceInteraction"

        var isServiceActive: Boolean = false
            private set

        @Volatile
        var instance: AloneVoiceInteractionService? = null
            private set

        fun showAssistantSession(args: Bundle? = null): Boolean {
            val s = instance
            if (s != null) {
                Log.i(TAG, "[ALONE-PIPELINE] Opening system VoiceInteractionSession via active service...")
                return try {
                    s.showSession(
                        args ?: Bundle(),
                        VoiceInteractionSession.SHOW_SOURCE_ASSIST_GESTURE
                    )
                    true
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to show session: ${e.message}")
                    false
                }
            } else {
                Log.w(TAG, "showAssistantSession: VoiceInteractionService instance is null")
                return false
            }
        }
    }

    private var assistantController: AloneAssistantController? = null

    override fun onReady() {
        super.onReady()
        instance = this
        isServiceActive = true
        Log.i(TAG, "[ALONE-PIPELINE] 1. Android starts ALONE VoiceInteractionService -> Service becomes READY")

        assistantController = AloneAssistantController.getOrCreate(this).apply {
            onSystemAssistantReady()
        }
    }

    override fun onShutdown() {
        super.onShutdown()
        Log.i(TAG, "ALONE VoiceInteractionService is onShutdown(). Releasing audio & wake resources...")
        assistantController?.onSystemAssistantShutdown()
        assistantController = null

        if (instance == this) {
            instance = null
        }
        isServiceActive = false
    }
}
