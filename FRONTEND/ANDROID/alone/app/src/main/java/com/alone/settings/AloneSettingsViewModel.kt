package com.alone.settings

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alone.accessibility.AloneAccessibilityService
import com.alone.assistant.AloneAssistantRoleManager
import com.alone.assistant.AloneVoiceInteractionService
import com.alone.brain.MistralClient
import com.alone.permissions.AlonePermissionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.alone.auth.SupabaseAuthManager
import kotlinx.coroutines.Dispatchers

data class UserProfileState(
    val email: String = "navyaaiagency@gmail.com",
    val fullName: String = "ALONE User",
    val subscriptionTier: String = "Free",
    val avatarUrl: String? = null,
    val isLoading: Boolean = false
)

data class SystemStatusState(
    val isDefaultAssistant: Boolean = false,
    val isVoiceInteractionReady: Boolean = false,
    val isMicrophoneAllowed: Boolean = false,
    val isWakeWordModelInstalled: Boolean = false,
    val wakeWordModelDetail: String = "Wake-word model not installed",
    val isSpeechRecognitionReady: Boolean = true,
    val isMistralBrainConfigured: Boolean = false,
    val isScreenContextAvailable: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isLiquidIntelligenceReady: Boolean = true,
    val isToolsExecutionReady: Boolean = true,
    val isMemoryActive: Boolean = true
)

class AloneSettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AloneSettingsRepository(application)
    val roleManager = AloneAssistantRoleManager(application)
    val permissionManager = AlonePermissionManager(application)

    private val _systemStatus = MutableStateFlow(inspectRuntimeStatus())
    val systemStatus: StateFlow<SystemStatusState> = _systemStatus

    private val _userProfile = MutableStateFlow(UserProfileState())
    val userProfile: StateFlow<UserProfileState> = _userProfile

    val settings: StateFlow<AloneSettings> = repository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AloneSettings()
        )

    init {
        fetchSupabaseUserData()
    }

    fun fetchSupabaseUserData() {
        viewModelScope.launch(Dispatchers.IO) {
            val auth = SupabaseAuthManager.getInstance(getApplication())
            val localUser = auth.getCurrentUser()
            if (localUser != null) {
                _userProfile.value = _userProfile.value.copy(
                    email = if (localUser.email.isNotBlank()) localUser.email else "navyaaiagency@gmail.com",
                    fullName = localUser.fullName,
                    subscriptionTier = if (localUser.isGuest) "Guest" else "Free",
                    avatarUrl = localUser.avatarUrl,
                    isLoading = true
                )
            }
            try {
                val freshDetails = auth.fetchProfileFromSupabase()
                if (freshDetails != null) {
                    _userProfile.value = UserProfileState(
                        email = freshDetails.email,
                        fullName = freshDetails.fullName,
                        subscriptionTier = freshDetails.tier,
                        avatarUrl = freshDetails.avatarUrl,
                        isLoading = false
                    )
                } else {
                    _userProfile.value = _userProfile.value.copy(isLoading = false)
                }
            } catch (e: Exception) {
                _userProfile.value = _userProfile.value.copy(isLoading = false)
            }
        }
    }

    fun refreshStatus() {
        _systemStatus.value = inspectRuntimeStatus()
        fetchSupabaseUserData()
    }

    private fun inspectRuntimeStatus(): SystemStatusState {
        val context = getApplication<Application>()
        val isDefault = roleManager.isAloneDefaultAssistant()
        val isVoiceReady = AloneVoiceInteractionService.isServiceActive || isDefault
        val isMicAllowed = permissionManager.hasRecordAudioPermission()
        val isA11y = AloneAccessibilityService.isEnabled(context)

        // Truthful check for physical Hey ALONE keyword model
        val hasCustomModel = try {
            val list = context.assets.list("models") ?: emptyArray()
            list.any { it.contains("hey_alone", ignoreCase = true) || it.endsWith(".ppn", ignoreCase = true) }
        } catch (e: Exception) {
            false
        }

        val wakeModelDetail = if (hasCustomModel) {
            "Model Loaded (Custom 'Hey ALONE' Porcupine Engine)"
        } else {
            "Wake-word model not installed (Requires trained 'Hey ALONE' .ppn in assets/models)"
        }

        val hasMistralKey = !MistralClient.globalApiKey.isNullOrBlank() ||
                !System.getenv("MISTRAL_API_KEY").isNullOrBlank() ||
                !System.getProperty("MISTRAL_API_KEY").isNullOrBlank()

        return SystemStatusState(
            isDefaultAssistant = isDefault,
            isVoiceInteractionReady = isVoiceReady,
            isMicrophoneAllowed = isMicAllowed,
            isWakeWordModelInstalled = hasCustomModel,
            wakeWordModelDetail = wakeModelDetail,
            isSpeechRecognitionReady = true,
            isMistralBrainConfigured = hasMistralKey,
            isScreenContextAvailable = isA11y || isDefault,
            isAccessibilityEnabled = isA11y,
            isLiquidIntelligenceReady = true,
            isToolsExecutionReady = true,
            isMemoryActive = true
        )
    }

    // --- Setting Mutators ---

    fun setAssistantEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateAssistantEnabled(enabled) }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch { 
            repository.updateWakeWordEnabled(enabled)
            try {
                val wakeManager = com.alone.integrations.voice.wake.AloneWakeManager.getInstance(getApplication())
                val privacyManager = com.alone.integrations.voice.wake.AloneWakePrivacyManager(getApplication())
                privacyManager.setWakeEnabled(enabled)
                if (enabled) {
                    wakeManager.start()
                } else {
                    wakeManager.stop()
                }
            } catch (e: Exception) {
                android.util.Log.w("AloneSettingsVM", "Error updating wake manager state: ${e.message}")
            }
        }
    }

    fun setWakeWordSensitivity(sensitivity: String) {
        viewModelScope.launch { repository.updateWakeWordSensitivity(sensitivity) }
    }

    fun setMistralModel(model: String) {
        viewModelScope.launch { repository.updateMistralModel(model) }
    }

    fun setScreenContextEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateScreenContextEnabled(enabled) }
    }

    fun setMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateMemoryEnabled(enabled) }
    }

    fun setLiquidVisualizerEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateLiquidVisualizerEnabled(enabled) }
    }

    fun setSpeechSpeed(speed: Float) {
        viewModelScope.launch { repository.updateSpeechSpeed(speed) }
    }

    fun setSelectedVoice(voice: String) {
        viewModelScope.launch { repository.updateSelectedVoice(voice) }
    }

    fun setToolCallingEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateToolCallingEnabled(enabled) }
    }

    fun setReasoningMode(enabled: Boolean) {
        viewModelScope.launch { repository.updateReasoningMode(enabled) }
    }

    fun setWebAccess(enabled: Boolean) {
        viewModelScope.launch { repository.updateWebAccess(enabled) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun clearStoredMemory() {
        viewModelScope.launch { repository.clearStoredMemory() }
    }

    fun requestAssistantRole(activity: Activity) {
        roleManager.requestAssistantRole(activity)
    }

    fun openAssistantSettings() {
        roleManager.openAssistantSettings()
    }

    // --- Message Awareness Mutators ---

    fun setMessageAwarenessEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateMessageAwarenessEnabled(enabled) }
    }

    fun setAnnounceNewMessages(enabled: Boolean) {
        viewModelScope.launch { repository.updateAnnounceNewMessages(enabled) }
    }

    fun setSpeakMessageContent(enabled: Boolean) {
        viewModelScope.launch { repository.updateSpeakMessageContent(enabled) }
    }

    fun setSpeakSenderName(enabled: Boolean) {
        viewModelScope.launch { repository.updateSpeakSenderName(enabled) }
    }

    fun setShowAssistantUiOnMessage(enabled: Boolean) {
        viewModelScope.launch { repository.updateShowAssistantUiOnMessage(enabled) }
    }

    fun setOnlyAnnounceImportant(enabled: Boolean) {
        viewModelScope.launch { repository.updateOnlyAnnounceImportant(enabled) }
    }

    fun setSuppressDuringCalls(enabled: Boolean) {
        viewModelScope.launch { repository.updateSuppressDuringCalls(enabled) }
    }

    fun setSuppressDuringGaming(enabled: Boolean) {
        viewModelScope.launch { repository.updateSuppressDuringGaming(enabled) }
    }

    fun setSuppressDuringDnd(enabled: Boolean) {
        viewModelScope.launch { repository.updateSuppressDuringDnd(enabled) }
    }

    fun setLockScreenMessageBehavior(behavior: String) {
        viewModelScope.launch { repository.updateLockScreenMessageBehavior(behavior) }
    }

    fun openNotificationAccessSettings() {
        val context = getApplication<Application>()
        com.alone.notifications.AloneNotificationAccessManager.openNotificationAccessSettings(context)
    }

    fun isNotificationAccessGranted(): Boolean {
        val context = getApplication<Application>()
        return com.alone.notifications.AloneNotificationAccessManager.isNotificationAccessEnabled(context)
    }

    fun isCallNotificationsGranted(): Boolean {
        return permissionManager.hasCallNotificationsPermission()
    }

    fun setAllNotificationApps(allSelected: Boolean, allPackages: Set<String>) {
        viewModelScope.launch {
            if (allSelected) {
                repository.updateNotificationAppAccess(true, allPackages)
            } else {
                repository.updateNotificationAppAccess(false, emptySet())
            }
        }
    }

    fun toggleNotificationApp(packageName: String, allPackages: Set<String>) {
        viewModelScope.launch {
            val currentSettings = settings.value
            val currentSelected = if (currentSettings.allowAllNotificationApps) {
                allPackages.toMutableSet()
            } else {
                currentSettings.selectedNotificationPackages.toMutableSet()
            }

            if (currentSelected.contains(packageName)) {
                currentSelected.remove(packageName)
            } else {
                currentSelected.add(packageName)
            }

            val isAllSelected = currentSelected.size >= allPackages.size
            repository.updateNotificationAppAccess(isAllSelected, currentSelected)
        }
    }

    fun setAppNotificationInforming(packageName: String, enabled: Boolean, allPackages: Set<String>) {
        viewModelScope.launch {
            val currentSettings = settings.value
            val currentSelected = if (currentSettings.allowAllNotificationApps) {
                allPackages.toMutableSet()
            } else {
                currentSettings.selectedNotificationPackages.toMutableSet()
            }

            if (enabled) {
                currentSelected.add(packageName)
            } else {
                currentSelected.remove(packageName)
            }

            val isAllSelected = currentSelected.size >= allPackages.size
            repository.updateNotificationAppAccess(isAllSelected, currentSelected)
        }
    }

    fun setStopInformingOnPowerButton(enabled: Boolean) {
        viewModelScope.launch { repository.updateStopInformingOnPowerButton(enabled) }
    }

    fun setAppEmergencyInforming(packageName: String, emergencyOnly: Boolean) {
        viewModelScope.launch {
            val currentSettings = settings.value
            val currentEmergency = currentSettings.emergencyOnlyNotificationPackages.toMutableSet()
            if (emergencyOnly) {
                currentEmergency.add(packageName)
            } else {
                currentEmergency.remove(packageName)
            }
            repository.updateEmergencyOnlyPackages(currentEmergency)
        }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { repository.updateHapticFeedbackEnabled(enabled) }
    }

    fun setColorMode(mode: String) {
        viewModelScope.launch { repository.updateColorMode(mode) }
    }

    fun setFontStyle(font: String) {
        viewModelScope.launch { repository.updateFontStyle(font) }
    }

    suspend fun deleteAccountAndAllData(enteredEmail: String): Result<String> {
        val auth = SupabaseAuthManager.getInstance(getApplication())
        val result = auth.deleteAccountAndAllData(enteredEmail)
        if (result.isSuccess) {
            fetchSupabaseUserData()
        }
        return result
    }
}
