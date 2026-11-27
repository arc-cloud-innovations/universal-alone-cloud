package com.alone.cloud

import android.content.Context
import android.content.Intent
import android.util.Log
import com.alone.assistant.AloneAssistantActivity
import com.alone.assistant.digital.AloneDigitalAssistantController
import com.alone.assistant.digital.AloneJarvisSynthesizer
import com.alone.voice.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Monitors dispatched Antigravity tasks in the background.
 * When a task completes on the macOS host, this watcher automatically activates
 * the ALONE Digital AI Assistant (bringing up the screen) and speaks the Jarvis briefing.
 */
class AntigravityTaskCompletionWatcher private constructor(private val appContext: Context) {

    companion object {
        private const val TAG = "AgyCompletionWatcher"

        @Volatile
        private var instance: AntigravityTaskCompletionWatcher? = null

        fun getInstance(context: Context): AntigravityTaskCompletionWatcher {
            return instance ?: synchronized(this) {
                instance ?: AntigravityTaskCompletionWatcher(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeWatchedTasks = ConcurrentHashMap<String, String>() // taskId -> goal

    /**
     * Registers a newly submitted task for background tracking.
     */
    fun watchTask(taskId: String, goal: String) {
        if (activeWatchedTasks.containsKey(taskId)) return
        activeWatchedTasks[taskId] = goal
        Log.i(TAG, "Watching background task [$taskId]: $goal")

        scope.launch {
            val client = AntigravityCloudClient.getInstance(appContext)
            var attempts = 0
            val maxAttempts = 300 // up to 300 * 1.5s = 7.5 minutes

            while (attempts < maxAttempts && activeWatchedTasks.containsKey(taskId)) {
                attempts++
                delay(1500)

                val (status, summary) = client.getTaskStatus(taskId)
                if (status in listOf("SUCCEEDED", "FAILED", "COMPLETED")) {
                    val isSuccess = (status != "FAILED")
                    activeWatchedTasks.remove(taskId)

                    Log.i(TAG, "Task [$taskId] finished with status $status. Triggering proactive auto-activation.")

                    // 1. Synthesize Jarvis 2-sentence executive summary
                    val jarvisBriefing = AloneJarvisSynthesizer.summarize(
                        goal = goal,
                        rawOutput = summary,
                        isSuccess = isSuccess
                    )

                    // 2. Update assistant controller state
                    try {
                        val controller = AloneDigitalAssistantController.getInstance(appContext)
                        controller.onTaskCompletedInBackground(taskId, jarvisBriefing, isSuccess)
                    } catch (e: Exception) {
                        Log.w(TAG, "Error notifying controller: ${e.message}")
                    }

                    // 3. Proactively wake & launch AloneAssistantActivity overlay
                    try {
                        val launchIntent = Intent(appContext, AloneAssistantActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra("START_EXPANDED_TERMINAL", true)
                            putExtra("AUTO_ACTIVATED_SUMMARY", jarvisBriefing)
                            putExtra("AUTO_ACTIVATED_TASK_ID", taskId)
                        }
                        appContext.startActivity(launchIntent)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to proactively launch AloneAssistantActivity: ${e.message}")
                    }

                    // 4. Speak Jarvis briefing via VoiceManager TTS
                    try {
                        VoiceManager.getInstance(appContext).speak(
                            text = jarvisBriefing,
                            priority = com.alone.voice.SpeechPriority.USER_INTERACTION
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "TTS playback error: ${e.message}")
                    }

                    break
                }
            }
        }
    }
}
