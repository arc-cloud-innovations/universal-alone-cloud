package com.alone.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.alone.brain.MistralConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "alone_assistant_settings")

data class AloneSettings(
    val assistantEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = true,
    val wakeWordSensitivity: String = "Medium",
    val selectedVoice: String = "Natural AI",
    val selectedLanguage: String = "en-US",
    val speechSpeed: Float = 1.0f,
    val responseVolume: Float = 1.0f,
    val voiceInterruptionEnabled: Boolean = true,
    val handsFreeMode: Boolean = true,
    val selectedMistralModel: String = MistralConfig.MODEL_MEDIUM,
    val reasoningMode: Boolean = true,
    val webAccessEnabled: Boolean = true,
    val toolCallingEnabled: Boolean = true,
    val streamingResponse: Boolean = true,
    val responseLength: String = "Concise & Direct",
    val screenContextEnabled: Boolean = true,
    val screenshotContextEnabled: Boolean = true,
    val accessibilityContextEnabled: Boolean = true,
    val memoryEnabled: Boolean = true,
    val conversationHistoryEnabled: Boolean = true,
    val liquidVisualizerEnabled: Boolean = true,
    val orbSize: Float = 1.0f,
    val glowIntensity: Float = 1.0f,
    val animationIntensity: Float = 1.0f,
    val theme: String = "DARK",
    val onboardingCompleted: Boolean = false,
    val lockScreenAssistantEnabled: Boolean = false,
    val assistantNotificationsEnabled: Boolean = true,
    val messageAwarenessEnabled: Boolean = true,
    val announceNewMessages: Boolean = true,
    val speakMessageContent: Boolean = true,
    val speakSenderName: Boolean = true,
    val showAssistantUiOnMessage: Boolean = false,
    val stopInformingOnPowerButton: Boolean = true,
    val onlyAnnounceImportant: Boolean = false,
    val suppressDuringCalls: Boolean = true,
    val suppressDuringGaming: Boolean = true,
    val suppressDuringDnd: Boolean = true,
    val lockScreenMessageBehavior: String = "SENDER_ONLY",
    val hapticFeedbackEnabled: Boolean = true,
    val colorMode: String = "System",
    val fontStyle: String = "Default",
    val allowAllNotificationApps: Boolean = false,
    val selectedNotificationPackages: Set<String> = emptySet(),
    val emergencyOnlyNotificationPackages: Set<String> = setOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.samsung.android.messaging")
)

class AloneSettingsRepository(private val context: Context) {

    private object PreferencesKeys {
        val ASSISTANT_ENABLED = booleanPreferencesKey("assistant_enabled")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_SENSITIVITY = stringPreferencesKey("wake_word_sensitivity")
        val SELECTED_VOICE = stringPreferencesKey("selected_voice")
        val SELECTED_LANGUAGE = stringPreferencesKey("selected_language")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val RESPONSE_VOLUME = floatPreferencesKey("response_volume")
        val VOICE_INTERRUPTION = booleanPreferencesKey("voice_interruption")
        val HANDS_FREE = booleanPreferencesKey("hands_free")
        val MISTRAL_MODEL = stringPreferencesKey("mistral_model")
        val REASONING_MODE = booleanPreferencesKey("reasoning_mode")
        val WEB_ACCESS = booleanPreferencesKey("web_access")
        val TOOL_CALLING = booleanPreferencesKey("tool_calling")
        val STREAMING_RESPONSE = booleanPreferencesKey("streaming_response")
        val RESPONSE_LENGTH = stringPreferencesKey("response_length")
        val SCREEN_CONTEXT = booleanPreferencesKey("screen_context")
        val SCREENSHOT_CONTEXT = booleanPreferencesKey("screenshot_context")
        val A11Y_CONTEXT = booleanPreferencesKey("a11y_context")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val CONV_HISTORY = booleanPreferencesKey("conv_history")
        val LIQUID_VISUALIZER = booleanPreferencesKey("liquid_visualizer")
        val ORB_SIZE = floatPreferencesKey("orb_size")
        val GLOW_INTENSITY = floatPreferencesKey("glow_intensity")
        val ANIMATION_INTENSITY = floatPreferencesKey("animation_intensity")
        val THEME = stringPreferencesKey("theme")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val LOCK_SCREEN_ASSISTANT = booleanPreferencesKey("lock_screen_assistant")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val MESSAGE_AWARENESS_ENABLED = booleanPreferencesKey("message_awareness_enabled")
        val ANNOUNCE_NEW_MESSAGES = booleanPreferencesKey("announce_new_messages")
        val SPEAK_MESSAGE_CONTENT = booleanPreferencesKey("speak_message_content")
        val SPEAK_SENDER_NAME = booleanPreferencesKey("speak_sender_name")
        val SHOW_ASSISTANT_UI_ON_MESSAGE = booleanPreferencesKey("show_assistant_ui_on_message")
        val ONLY_ANNOUNCE_IMPORTANT = booleanPreferencesKey("only_announce_important")
        val SUPPRESS_DURING_CALLS = booleanPreferencesKey("suppress_during_calls")
        val SUPPRESS_DURING_GAMING = booleanPreferencesKey("suppress_during_gaming")
        val SUPPRESS_DURING_DND = booleanPreferencesKey("suppress_during_dnd")
        val LOCK_SCREEN_MESSAGE_BEHAVIOR = stringPreferencesKey("lock_screen_message_behavior")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val COLOR_MODE = stringPreferencesKey("color_mode")
        val FONT_STYLE = stringPreferencesKey("font_style")
        val ALLOW_ALL_NOTIFICATION_APPS = booleanPreferencesKey("allow_all_notification_apps")
        val SELECTED_NOTIFICATION_PACKAGES = stringSetPreferencesKey("selected_notification_packages")
        val EMERGENCY_ONLY_NOTIFICATION_PACKAGES = stringSetPreferencesKey("emergency_only_notification_packages")
        val STOP_INFORMING_ON_POWER_BUTTON = booleanPreferencesKey("stop_informing_on_power_button")
    }

    val settingsFlow: Flow<AloneSettings> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            AloneSettings(
                assistantEnabled = preferences[PreferencesKeys.ASSISTANT_ENABLED] ?: true,
                wakeWordEnabled = preferences[PreferencesKeys.WAKE_WORD_ENABLED] ?: true,
                wakeWordSensitivity = preferences[PreferencesKeys.WAKE_WORD_SENSITIVITY] ?: "Medium",
                selectedVoice = preferences[PreferencesKeys.SELECTED_VOICE] ?: "Natural AI",
                selectedLanguage = preferences[PreferencesKeys.SELECTED_LANGUAGE] ?: "en-US",
                speechSpeed = preferences[PreferencesKeys.SPEECH_SPEED] ?: 1.0f,
                responseVolume = preferences[PreferencesKeys.RESPONSE_VOLUME] ?: 1.0f,
                voiceInterruptionEnabled = preferences[PreferencesKeys.VOICE_INTERRUPTION] ?: true,
                handsFreeMode = preferences[PreferencesKeys.HANDS_FREE] ?: true,
                selectedMistralModel = (preferences[PreferencesKeys.MISTRAL_MODEL] ?: MistralConfig.MODEL_MEDIUM).let { m ->
                    if (m.isBlank() || m.contains("ministral", ignoreCase = true) || m.contains("mistral", ignoreCase = true)) {
                        com.alone.brain.StoneConfig.MODEL_ANTIGRAVITY_AUTO
                    } else {
                        m
                    }
                },
                reasoningMode = preferences[PreferencesKeys.REASONING_MODE] ?: true,
                webAccessEnabled = preferences[PreferencesKeys.WEB_ACCESS] ?: true,
                toolCallingEnabled = preferences[PreferencesKeys.TOOL_CALLING] ?: true,
                streamingResponse = preferences[PreferencesKeys.STREAMING_RESPONSE] ?: true,
                responseLength = preferences[PreferencesKeys.RESPONSE_LENGTH] ?: "Concise & Direct",
                screenContextEnabled = preferences[PreferencesKeys.SCREEN_CONTEXT] ?: true,
                screenshotContextEnabled = preferences[PreferencesKeys.SCREENSHOT_CONTEXT] ?: true,
                accessibilityContextEnabled = preferences[PreferencesKeys.A11Y_CONTEXT] ?: true,
                memoryEnabled = preferences[PreferencesKeys.MEMORY_ENABLED] ?: true,
                conversationHistoryEnabled = preferences[PreferencesKeys.CONV_HISTORY] ?: true,
                liquidVisualizerEnabled = preferences[PreferencesKeys.LIQUID_VISUALIZER] ?: true,
                orbSize = preferences[PreferencesKeys.ORB_SIZE] ?: 1.0f,
                glowIntensity = preferences[PreferencesKeys.GLOW_INTENSITY] ?: 1.0f,
                animationIntensity = preferences[PreferencesKeys.ANIMATION_INTENSITY] ?: 1.0f,
                theme = preferences[PreferencesKeys.THEME] ?: "DARK",
                onboardingCompleted = preferences[PreferencesKeys.ONBOARDING_COMPLETED] ?: false,
                lockScreenAssistantEnabled = preferences[PreferencesKeys.LOCK_SCREEN_ASSISTANT] ?: false,
                assistantNotificationsEnabled = preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] ?: true,
                messageAwarenessEnabled = preferences[PreferencesKeys.MESSAGE_AWARENESS_ENABLED] ?: true,
                announceNewMessages = preferences[PreferencesKeys.ANNOUNCE_NEW_MESSAGES] ?: true,
                speakMessageContent = preferences[PreferencesKeys.SPEAK_MESSAGE_CONTENT] ?: true,
                speakSenderName = preferences[PreferencesKeys.SPEAK_SENDER_NAME] ?: true,
                showAssistantUiOnMessage = preferences[PreferencesKeys.SHOW_ASSISTANT_UI_ON_MESSAGE] ?: false,
                stopInformingOnPowerButton = preferences[PreferencesKeys.STOP_INFORMING_ON_POWER_BUTTON] ?: true,
                onlyAnnounceImportant = preferences[PreferencesKeys.ONLY_ANNOUNCE_IMPORTANT] ?: false,
                suppressDuringCalls = preferences[PreferencesKeys.SUPPRESS_DURING_CALLS] ?: true,
                suppressDuringGaming = preferences[PreferencesKeys.SUPPRESS_DURING_GAMING] ?: true,
                suppressDuringDnd = preferences[PreferencesKeys.SUPPRESS_DURING_DND] ?: true,
                lockScreenMessageBehavior = preferences[PreferencesKeys.LOCK_SCREEN_MESSAGE_BEHAVIOR] ?: "SENDER_ONLY",
                hapticFeedbackEnabled = preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true,
                colorMode = preferences[PreferencesKeys.COLOR_MODE] ?: "System",
                fontStyle = preferences[PreferencesKeys.FONT_STYLE] ?: "Default",
                allowAllNotificationApps = preferences[PreferencesKeys.ALLOW_ALL_NOTIFICATION_APPS] ?: false,
                selectedNotificationPackages = preferences[PreferencesKeys.SELECTED_NOTIFICATION_PACKAGES] ?: emptySet(),
                emergencyOnlyNotificationPackages = preferences[PreferencesKeys.EMERGENCY_ONLY_NOTIFICATION_PACKAGES] ?: setOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.samsung.android.messaging")
            )
        }

    suspend fun updateAssistantEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.ASSISTANT_ENABLED] = enabled }
    }

    suspend fun updateWakeWordEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun updateWakeWordSensitivity(sensitivity: String) {
        context.dataStore.edit { it[PreferencesKeys.WAKE_WORD_SENSITIVITY] = sensitivity }
    }

    suspend fun updateMistralModel(model: String) {
        context.dataStore.edit { it[PreferencesKeys.MISTRAL_MODEL] = model }
        MistralConfig.activeModel = model
    }

    suspend fun updateScreenContextEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SCREEN_CONTEXT] = enabled }
    }

    suspend fun updateMemoryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.MEMORY_ENABLED] = enabled }
    }

    suspend fun updateLiquidVisualizerEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.LIQUID_VISUALIZER] = enabled }
    }

    suspend fun updateOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun updateSpeechSpeed(speed: Float) {
        context.dataStore.edit { it[PreferencesKeys.SPEECH_SPEED] = speed }
    }

    suspend fun updateSelectedVoice(voice: String) {
        context.dataStore.edit { it[PreferencesKeys.SELECTED_VOICE] = voice }
    }

    suspend fun updateToolCallingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.TOOL_CALLING] = enabled }
    }

    suspend fun updateReasoningMode(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.REASONING_MODE] = enabled }
    }

    suspend fun updateWebAccess(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.WEB_ACCESS] = enabled }
    }

    suspend fun updateMessageAwarenessEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.MESSAGE_AWARENESS_ENABLED] = enabled }
    }

    suspend fun updateAnnounceNewMessages(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.ANNOUNCE_NEW_MESSAGES] = enabled }
    }

    suspend fun updateSpeakMessageContent(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SPEAK_MESSAGE_CONTENT] = enabled }
    }

    suspend fun updateSpeakSenderName(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SPEAK_SENDER_NAME] = enabled }
    }

    suspend fun updateShowAssistantUiOnMessage(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SHOW_ASSISTANT_UI_ON_MESSAGE] = enabled }
    }

    suspend fun updateOnlyAnnounceImportant(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.ONLY_ANNOUNCE_IMPORTANT] = enabled }
    }

    suspend fun updateSuppressDuringCalls(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SUPPRESS_DURING_CALLS] = enabled }
    }

    suspend fun updateSuppressDuringGaming(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SUPPRESS_DURING_GAMING] = enabled }
    }

    suspend fun updateSuppressDuringDnd(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SUPPRESS_DURING_DND] = enabled }
    }

    suspend fun updateLockScreenMessageBehavior(behavior: String) {
        context.dataStore.edit { it[PreferencesKeys.LOCK_SCREEN_MESSAGE_BEHAVIOR] = behavior }
    }

    suspend fun updateHapticFeedbackEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] = enabled }
    }

    suspend fun updateColorMode(mode: String) {
        context.dataStore.edit { it[PreferencesKeys.COLOR_MODE] = mode }
    }

    suspend fun updateFontStyle(font: String) {
        context.dataStore.edit { it[PreferencesKeys.FONT_STYLE] = font }
    }

    suspend fun updateNotificationAppAccess(allSelected: Boolean, packages: Set<String>) {
        context.dataStore.edit {
            it[PreferencesKeys.ALLOW_ALL_NOTIFICATION_APPS] = allSelected
            it[PreferencesKeys.SELECTED_NOTIFICATION_PACKAGES] = packages
        }
    }

    suspend fun updateEmergencyOnlyPackages(packages: Set<String>) {
        context.dataStore.edit {
            it[PreferencesKeys.EMERGENCY_ONLY_NOTIFICATION_PACKAGES] = packages
        }
    }

    suspend fun updateStopInformingOnPowerButton(enabled: Boolean) {
        context.dataStore.edit {
            it[PreferencesKeys.STOP_INFORMING_ON_POWER_BUTTON] = enabled
        }
    }

    suspend fun clearHistory() {
        // Clear runtime conversation context
        com.alone.brain.response.ConversationContext.instance.clear()
    }

    suspend fun clearStoredMemory() {
        // Clear memory
        com.alone.brain.response.ConversationContext.instance.clear()
    }
}
