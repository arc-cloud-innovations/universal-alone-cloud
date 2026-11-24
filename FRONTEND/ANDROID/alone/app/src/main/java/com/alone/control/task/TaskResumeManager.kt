package com.alone.control.task

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.alone.accessibility.AccessibilityStateManager
import com.alone.control.ControlStone
import com.alone.control.session.AccessibilitySessionManager
import com.alone.voice.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Persists tasks that are temporarily paused awaiting Android Accessibility enablement,
 * and automatically resumes their execution from the exact step once the service connects.
 */
class TaskResumeManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "TaskResumeManager"
        private const val PREFS_NAME = "alone_task_resume_prefs"
        private const val KEY_PENDING_TASK = "key_pending_task"

        @Volatile
        private var instance: TaskResumeManager? = null

        fun getInstance(context: Context): TaskResumeManager {
            return instance ?: synchronized(this) {
                instance ?: TaskResumeManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Volatile
    private var isResuming = false

    init {
        // Register listener with AccessibilityStateManager for automatic wakeup
        AccessibilityStateManager.getInstance(context).addEnablementListener {
            scope.launch {
                onAccessibilityEnabled()
            }
        }
    }

    /**
     * Persists a pending task to disk so it survives app backgrounding and process recreation.
     */
    fun savePendingTask(task: PendingTask) {
        Log.i(TAG, "Saving pending task [${task.taskId}] (${task.appName} - ${task.operation}) to storage.")
        prefs.edit().putString(KEY_PENDING_TASK, task.toJson()).apply()
    }

    fun getPendingTask(): PendingTask? {
        val jsonStr = prefs.getString(KEY_PENDING_TASK, null) ?: return null
        return PendingTask.fromJson(jsonStr)
    }

    fun hasPendingTask(): Boolean {
        return prefs.contains(KEY_PENDING_TASK)
    }

    fun clearPendingTask() {
        Log.i(TAG, "Clearing pending task from storage.")
        prefs.edit().remove(KEY_PENDING_TASK).apply()
    }

    /**
     * Invoked when Accessibility is enabled by the user in Android settings.
     */
    suspend fun onAccessibilityEnabled() {
        if (isResuming) {
            Log.d(TAG, "Task resumption already in progress, skipping duplicate trigger.")
            return
        }

        val pending = getPendingTask()
        if (pending == null) {
            Log.d(TAG, "No pending task to resume.")
            return
        }

        if (!pending.resumeAfterAccessibilityEnabled) {
            Log.d(TAG, "Task ${pending.taskId} is marked to not resume automatically.")
            return
        }

        isResuming = true
        try {
            Log.i(TAG, "Accessibility detected enabled! Resuming pending task [${pending.taskId}] from step ${pending.currentStep}.")

            // Announce resumption to user via TTS
            val voiceManager = VoiceManager.getInstance(context)
            voiceManager.speak(AccessibilityStateManager.PROMPT_ACCESSIBILITY_ENABLED)

            delay(1200L) // Wait for TTS speech to begin and window transitions to settle

            // Mark session as active
            AccessibilitySessionManager.getInstance(context).startTemporarySession(pending.taskId)

            // Execute through ControlStone
            val controlStone = ControlStone.getInstance(context)
            val task = pending.toControlTask()
            val result = controlStone.executeTask(task)

            if (result.success) {
                Log.i(TAG, "Pending task [${pending.taskId}] completed successfully.")
                clearPendingTask()

                // Post-task behavior: check if accessibility is no longer required
                AccessibilitySessionManager.getInstance(context).onTaskFinished(context)
            } else {
                Log.w(TAG, "Resumed task [${pending.taskId}] failed: ${result.error}")
                // If it failed for other reasons, clear pending task so user isn't stuck
                clearPendingTask()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resuming pending task", e)
            clearPendingTask()
        } finally {
            isResuming = false
            AccessibilityStateManager.getInstance(context).resetRequestState()
        }
    }
}
