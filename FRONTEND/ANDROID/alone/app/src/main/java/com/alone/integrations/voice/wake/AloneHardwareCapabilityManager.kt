package com.alone.integrations.voice.wake

import android.content.Context
import android.os.Build
import android.service.voice.VoiceInteractionService
import android.util.Log

/**
 * Discovers and audits Android system-level and DSP hardware hotword capabilities.
 *
 * Verifies:
 * 1. Default Voice Assistant status (Settings.Secure.VOICE_INTERACTION_SERVICE).
 * 2. Hardware DSP hotword capability via hidden reflection on VoiceInteractionService.
 * 3. Exact device and OEM support.
 */
class AloneHardwareCapabilityManager(private val context: Context) {

    companion object {
        private const val TAG = "AloneHardwareCap"
    }

    data class HardwareAuditResult(
        val isDefaultVoiceAssistant: Boolean,
        val isHardwareDspAvailable: Boolean,
        val isCustomModelEnrollable: Boolean,
        val supportedDetails: String
    )

    fun auditHardwareCapabilities(serviceInstance: VoiceInteractionService? = null): HardwareAuditResult {
        // 1. Check if ALONE is selected as the system default voice interaction service
        val currentService = try {
            android.provider.Settings.Secure.getString(
                context.contentResolver,
                "voice_interaction_service"
            )
        } catch (e: Exception) {
            null
        }

        val isDefaultAssistant = currentService?.contains(context.packageName) == true

        var dspSupported = false
        var enrollable = false
        val details = StringBuilder()

        details.append("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}); ")
        details.append("DefaultAssistant: $isDefaultAssistant; ")

        if (serviceInstance != null && isDefaultAssistant) {
            try {
                // AlwaysOnHotwordDetector is protected/hidden from public SDK in modern Android
                // Probe via reflection to check if OEM firmware exposes hotword detector
                val method = serviceInstance.javaClass.methods.firstOrNull { 
                    it.name == "createAlwaysOnHotwordDetector" 
                }

                if (method != null) {
                    details.append("createAlwaysOnHotwordDetector method present; ")
                    dspSupported = true
                    // On non-OEM system partition builds, custom KWS weights cannot be flashed to DSP
                    enrollable = false
                } else {
                    dspSupported = false
                    details.append("createAlwaysOnHotwordDetector absent from runtime; ")
                }
            } catch (e: Exception) {
                dspSupported = false
                details.append("Hardware DSP probe error: ${e.message}; ")
            }
        } else {
            dspSupported = false
            details.append("VoiceInteractionService not bound as active instance; ")
        }

        Log.i(TAG, "Hardware capability audit completed: dspSupported=$dspSupported, enrollable=$enrollable. Details: $details")

        return HardwareAuditResult(
            isDefaultVoiceAssistant = isDefaultAssistant,
            isHardwareDspAvailable = dspSupported,
            isCustomModelEnrollable = enrollable,
            supportedDetails = details.toString()
        )
    }
}
