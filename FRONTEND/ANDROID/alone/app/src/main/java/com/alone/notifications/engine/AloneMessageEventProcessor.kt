package com.alone.notifications.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.alone.assistant.AloneAssistantActivationManager
import com.alone.assistant.AloneAssistantController
import com.alone.assistant.AssistantEvent
import com.alone.assistant.AssistantState
import com.alone.notifications.classifier.NotificationDuplicateFilter
import com.alone.notifications.model.AloneMessageEvent
import com.alone.settings.AloneSettings
import com.alone.settings.AloneSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Core event processing engine for Background Message Awareness.
 *
 * Responsibilities:
 * - Filters duplicate/reposted notifications via NotificationDuplicateFilter.
 * - Enforces 1.5s aggregation window for rapidly arriving messages.
 * - Evaluates DND, in-call, lock-screen, and ALONE assistant states.
 * - Dispatches announcement to AloneAssistantActivationManager.
 * - Queues incoming messages if ALONE is currently speaking or listening.
 */
class AloneMessageEventProcessor(
    private val context: Context,
    private val duplicateFilter: NotificationDuplicateFilter = NotificationDuplicateFilter(),
    private val interruptionController: MessageInterruptionController = MessageInterruptionController(context),
    private val activationManager: AloneAssistantActivationManager = AloneAssistantActivationManager(context),
    private val settingsRepository: AloneSettingsRepository = AloneSettingsRepository(context)
) {

    companion object {
        private const val TAG = "Alone/MsgEventProc"
        private const val AGGREGATION_WINDOW_MS = 1500L

        /**
         * Determines whether an incoming message event qualifies as an emergency / urgent notification.
         */
        fun isEmergencyNotification(event: AloneMessageEvent): Boolean {
            val title = event.title?.lowercase().orEmpty()
            val text = event.messagePreview?.lowercase().orEmpty()
            val sender = event.senderName?.lowercase().orEmpty()
            val combined = "$title $text $sender"

            // Numeric OTP pattern (4-8 digits combined with otp/code/verification/pin/passcode)
            val otpRegex = Regex("""(?i)(otp|code|pin|password|verification|verify|secret|security|login).*?\b\d{4,8}\b|\b\d{4,8}\b.*?(?i)(otp|code|pin|password|verification|verify)""")
            if (otpRegex.containsMatchIn(combined)) {
                return true
            }

            val emergencyKeywords = listOf(
                // English
                "emergency", "urgent", "sos", "alert", "critical", "danger", "help",
                "hospital", "ambulance", "police", "doctor", "accident", "fire",
                "hazard", "threat", "immediate", "immediately", "call me back",
                "otp", "verification code", "security code", "security alert",
                "fraud", "blocked", "unauthorized", "login attempt", "bank alert",
                "transaction failed", "debit alert", "credit alert", "warning",
                "missed call", "calling", "card blocked", "code is", "your code",
                "passcode", "one time password", "authentication code", "critical alert",

                // Telugu
                "అత్యవసరం", "ఎమర్జెన్సీ", "ఆపద", "సహాయం", "ప్రమాదం", "వెంటనే",
                "హాస్పిటల్", "ఆసుపత్రి", "అంబులెన్స్", "పోలీస్", "డాక్టర్", "అలర్ట్",
                "ఓటీపీ", "కోడ్", "మిస్డ్ కాల్", "ఫోన్ చేయి", "డేంజర్", "హెల్ప్",
                "కాల్ చేయి", "పాస్‌వర్డ్",

                // Hindi
                "आपातकाल", "इमरजेंसी", "खतरा", "मदद", "तुरंत", "अलर्ट",
                "अस्पताल", "एम्बुलेंस", "पुलिस", "डॉक्टर", "दुर्घटना",
                "ओटीपी", "सुरक्षा", "मिस कॉल", "वार्निंग", "तत्काल"
            )

            return emergencyKeywords.any { keyword -> combined.contains(keyword) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val pendingBatch = mutableListOf<AloneMessageEvent>()
    private var batchRunnable: Runnable? = null
    private val queuedEvents = mutableListOf<AloneMessageEvent>()

    init {
        // Listen to assistant state changes to flush queued messages when ALONE returns to STANDBY
        val controller = AloneAssistantController.instance
        controller?.addEventListener { event ->
            if (event is AssistantEvent.SessionDismissed || controller.currentState == AssistantState.STANDBY) {
                flushQueuedMessages()
            }
        }
    }

    /**
     * Entry point called by AloneNotificationListenerService when a valid message event is detected.
     */
    fun onMessageNotificationReceived(event: AloneMessageEvent) {
        scope.launch {
            val settings = try {
                settingsRepository.settingsFlow.first()
            } catch (e: Exception) {
                AloneSettings()
            }

            // Strict Emergency Access Enforcement:
            // "here u can inform notifcations and messages of emergency enabled applications ok do it fast to fix this"
            val hasEmergencyAccess = settings.emergencyOnlyNotificationPackages.contains(event.packageName)
            if (!hasEmergencyAccess) {
                Log.i(TAG, "Suppressed notification from ${event.packageName}: Emergency Access is not enabled for this application")
                MessageAwarenessDebugTracker.recordEvent(
                    packageName = event.packageName,
                    applicationName = event.applicationName ?: "App",
                    sender = event.senderName,
                    wasProcessed = true,
                    wasActivated = false,
                    statusOrReason = "Suppressed: Emergency Access not enabled for this app"
                )
                return@launch
            }

            Log.i(TAG, "Notification accepted from emergency-enabled application (${event.packageName}): Informing user.")

            // 1. Duplicate & Repost Check
            if (duplicateFilter.isDuplicate(event)) {
                Log.d(TAG, "Suppressed duplicate/repost message from ${event.packageName}")
                return@launch
            }

            // 2. Interruption Evaluation
            val decision = interruptionController.evaluate(
                messageAwarenessEnabled = settings.messageAwarenessEnabled,
                announceNewMessages = settings.announceNewMessages,
                suppressDuringCalls = settings.suppressDuringCalls,
                suppressDuringDnd = settings.suppressDuringDnd,
                lockScreenBehavior = settings.lockScreenMessageBehavior
            )

            when (decision) {
                is InterruptionDecision.Suppress -> {
                    Log.i(TAG, "Suppressed message from ${event.packageName}: ${decision.reason}")
                    MessageAwarenessDebugTracker.recordEvent(
                        packageName = event.packageName,
                        applicationName = event.applicationName ?: "Messages",
                        sender = event.senderName,
                        wasProcessed = true,
                        wasActivated = false,
                        statusOrReason = "Suppressed: ${decision.reason}"
                    )
                }

                is InterruptionDecision.QueueForLater -> {
                    synchronized(queuedEvents) {
                        queuedEvents.add(event)
                    }
                    Log.i(TAG, "Queued message event from ${event.packageName} (Assistant currently active).")
                    MessageAwarenessDebugTracker.recordEvent(
                        packageName = event.packageName,
                        applicationName = event.applicationName ?: "Messages",
                        sender = event.senderName,
                        wasProcessed = true,
                        wasActivated = false,
                        statusOrReason = "Queued: Assistant speaking/listening"
                    )
                }

                is InterruptionDecision.Allow -> {
                    // 3. Aggregate rapid bursts within AGGREGATION_WINDOW_MS
                    scheduleBatchProcessing(event, settings)
                }
            }
        }
    }

    private fun scheduleBatchProcessing(event: AloneMessageEvent, settings: AloneSettings) {
        mainHandler.post {
            synchronized(pendingBatch) {
                pendingBatch.add(event)

                batchRunnable?.let { mainHandler.removeCallbacks(it) }

                val runnable = Runnable {
                    val batchToProcess: List<AloneMessageEvent>
                    synchronized(pendingBatch) {
                        batchToProcess = pendingBatch.toList()
                        pendingBatch.clear()
                    }
                    processBatch(batchToProcess, settings)
                }
                batchRunnable = runnable
                mainHandler.postDelayed(runnable, AGGREGATION_WINDOW_MS)
            }
        }
    }

    private fun processBatch(events: List<AloneMessageEvent>, settings: AloneSettings) {
        if (events.isEmpty()) return

        val isLocked = interruptionController.isDeviceLocked()
        val announcement = if (events.size == 1) {
            MessageAnnouncementFormatter.formatSingleMessage(
                event = events[0],
                speakSenderName = settings.speakSenderName,
                speakContent = settings.speakMessageContent,
                isDeviceLocked = isLocked,
                lockScreenBehavior = settings.lockScreenMessageBehavior
            )
        } else {
            MessageAnnouncementFormatter.formatMultipleMessages(
                events = events,
                speakSenderName = settings.speakSenderName
            )
        }

        // Activate the primary event (most recent in batch)
        val primaryEvent = events.last()
        activationManager.activateForMessage(
            event = primaryEvent,
            announcement = announcement,
            showUi = settings.showAssistantUiOnMessage
        )
    }

    private fun flushQueuedMessages() {
        val toFlush: List<AloneMessageEvent>
        synchronized(queuedEvents) {
            if (queuedEvents.isEmpty()) return
            toFlush = queuedEvents.toList()
            queuedEvents.clear()
        }

        scope.launch {
            val settings = try {
                settingsRepository.settingsFlow.first()
            } catch (e: Exception) {
                AloneSettings()
            }
            mainHandler.post {
                processBatch(toFlush, settings)
            }
        }
    }



    fun onNotificationRemoved(key: String) {
        duplicateFilter.onNotificationRemoved(key)
    }
}
