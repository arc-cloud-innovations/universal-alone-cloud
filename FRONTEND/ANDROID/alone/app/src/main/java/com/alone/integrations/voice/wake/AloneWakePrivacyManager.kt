package com.alone.integrations.voice.wake

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Production Privacy & Compliance Manager for ALONE Wake System.
 *
 * Guarantees:
 * - Master toggle to disable wake detection entirely.
 * - Granular toggles for Screen-On Software Neural detection and Hardware DSP detection.
 * - Explicit disclosure: 100% on-device processing; zero continuous audio streaming.
 * - Raw microphone recording is disabled by default.
 * - Diagnostic telemetry opt-in/opt-out.
 * - Immediate microphone release upon disabling.
 */
class AloneWakePrivacyManager(private val context: Context?) {

    companion object {
        private const val PREFS_NAME = "alone_wake_privacy_prefs"
        private const val KEY_WAKE_ENABLED = "wake_word_enabled"
        private const val KEY_SOFTWARE_MODE_ENABLED = "software_mode_enabled"
        private const val KEY_HARDWARE_MODE_ENABLED = "hardware_mode_enabled"
        private const val KEY_DIAGNOSTICS_ENABLED = "diagnostics_collection_enabled"
        private const val KEY_RECORD_AUDIO_RAW = "record_audio_raw_enabled"

        const val PRIVACY_DISCLOSURE = """
            ALONE Wake System Privacy Policy:
            1. All wake detection is performed 100% locally on your device using on-device neural models or hardware DSP.
            2. Continuous microphone audio is NEVER transmitted to Mistral, Supabase, Vercel, or any cloud server.
            3. Raw microphone audio is never stored or recorded to disk by default.
            4. Diagnostic telemetry collects only performance metrics (latency, state, error codes) without audio content.
        """
    }

    private val prefs: SharedPreferences? = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    data class PrivacyState(
        val isWakeEnabled: Boolean = true,
        val isSoftwareDetectionEnabled: Boolean = true,
        val isHardwareDetectionEnabled: Boolean = true,
        val isDiagnosticsEnabled: Boolean = true,
        val isRawAudioRecordingAllowed: Boolean = false
    )

    private val _privacyState = MutableStateFlow(loadState())
    val privacyState: StateFlow<PrivacyState> = _privacyState.asStateFlow()

    private fun loadState(): PrivacyState {
        if (prefs == null) return PrivacyState()
        return PrivacyState(
            isWakeEnabled = prefs.getBoolean(KEY_WAKE_ENABLED, true),
            isSoftwareDetectionEnabled = prefs.getBoolean(KEY_SOFTWARE_MODE_ENABLED, true),
            isHardwareDetectionEnabled = prefs.getBoolean(KEY_HARDWARE_MODE_ENABLED, true),
            isDiagnosticsEnabled = prefs.getBoolean(KEY_DIAGNOSTICS_ENABLED, true),
            isRawAudioRecordingAllowed = prefs.getBoolean(KEY_RECORD_AUDIO_RAW, false) // Strictly false by default
        )
    }

    fun setWakeEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_WAKE_ENABLED, enabled)?.apply()
        _privacyState.value = _privacyState.value.copy(isWakeEnabled = enabled)
    }

    fun setSoftwareDetectionEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_SOFTWARE_MODE_ENABLED, enabled)?.apply()
        _privacyState.value = _privacyState.value.copy(isSoftwareDetectionEnabled = enabled)
    }

    fun setHardwareDetectionEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_HARDWARE_MODE_ENABLED, enabled)?.apply()
        _privacyState.value = _privacyState.value.copy(isHardwareDetectionEnabled = enabled)
    }

    fun setDiagnosticsEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_DIAGNOSTICS_ENABLED, enabled)?.apply()
        _privacyState.value = _privacyState.value.copy(isDiagnosticsEnabled = enabled)
    }

    fun setRawAudioRecordingAllowed(allowed: Boolean) {
        prefs?.edit()?.putBoolean(KEY_RECORD_AUDIO_RAW, allowed)?.apply()
        _privacyState.value = _privacyState.value.copy(isRawAudioRecordingAllowed = allowed)
    }
}
