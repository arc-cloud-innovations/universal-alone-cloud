package com.alone.voice

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.voiceDataStore by preferencesDataStore(name = "alone_voice_settings")

data class VoiceSettings(
    val voiceEnabled: Boolean = true,
    val voiceLanguage: String = "AUTO", // AUTO, ENGLISH, TELUGU, MIXED
    val voiceProvider: String = "ANDROID_TTS", // ANDROID_TTS, CLOUD_NEURAL_TTS, LOCAL_NEURAL_TTS
    val speakingSpeed: Float = 0.92f,
    val voicePitch: Float = 0.82f,
    val autoLanguageDetection: Boolean = true,
    val interruptionEnabled: Boolean = true,
    val speakNotifications: Boolean = true
) {
    fun toVoiceProfile(): AloneVoiceProfile {
        return AloneVoiceProfile(
            speakingRate = speakingSpeed,
            pitch = voicePitch,
            interruptionEnabled = interruptionEnabled
        )
    }
}

/**
 * Dedicated repository for persisting ALONE voice settings.
 */
class VoiceSettingsRepository(private val context: Context) {

    private object Keys {
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val VOICE_PROVIDER = stringPreferencesKey("voice_provider")
        val SPEAKING_SPEED = floatPreferencesKey("speaking_speed")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val AUTO_LANGUAGE_DETECTION = booleanPreferencesKey("auto_language_detection")
        val INTERRUPTION_ENABLED = booleanPreferencesKey("interruption_enabled")
        val SPEAK_NOTIFICATIONS = booleanPreferencesKey("speak_notifications")
    }

    val voiceSettingsFlow: Flow<VoiceSettings> = context.voiceDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            VoiceSettings(
                voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
                voiceLanguage = prefs[Keys.VOICE_LANGUAGE] ?: "AUTO",
                voiceProvider = prefs[Keys.VOICE_PROVIDER] ?: "ANDROID_TTS",
                speakingSpeed = prefs[Keys.SPEAKING_SPEED] ?: 0.92f,
                voicePitch = prefs[Keys.VOICE_PITCH] ?: 0.82f,
                autoLanguageDetection = prefs[Keys.AUTO_LANGUAGE_DETECTION] ?: true,
                interruptionEnabled = prefs[Keys.INTERRUPTION_ENABLED] ?: true,
                speakNotifications = prefs[Keys.SPEAK_NOTIFICATIONS] ?: true
            )
        }

    suspend fun updateVoiceEnabled(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.VOICE_ENABLED] = enabled }
    }

    suspend fun updateVoiceLanguage(language: String) {
        context.voiceDataStore.edit { it[Keys.VOICE_LANGUAGE] = language }
    }

    suspend fun updateVoiceProvider(provider: String) {
        context.voiceDataStore.edit { it[Keys.VOICE_PROVIDER] = provider }
    }

    suspend fun updateSpeakingSpeed(speed: Float) {
        context.voiceDataStore.edit { it[Keys.SPEAKING_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun updateVoicePitch(pitch: Float) {
        context.voiceDataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.5f, 2.0f) }
    }

    suspend fun updateAutoLanguageDetection(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.AUTO_LANGUAGE_DETECTION] = enabled }
    }

    suspend fun updateInterruptionEnabled(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.INTERRUPTION_ENABLED] = enabled }
    }

    suspend fun updateSpeakNotifications(enabled: Boolean) {
        context.voiceDataStore.edit { it[Keys.SPEAK_NOTIFICATIONS] = enabled }
    }
}
