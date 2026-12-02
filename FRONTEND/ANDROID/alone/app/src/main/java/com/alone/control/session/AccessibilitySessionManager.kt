package com.alone.control.session

import android.content.Context
import android.util.Log
import com.alone.accessibility.AccessibilityStateManager
import com.alone.voice.VoiceManager
import java.util.UUID

data class AccessibilitySession(
    val sessionId: String = UUID.randomUUID().toString(),
    val taskId: String,
    val temporary: Boolean = true,
    val startedAt: Long = System.currentTimeMillis(),
    var isClosed: Boolean = false
)

/**
 * Tracks active and temporary accessibility sessions.
 * Never silently disables the service; instead offers post-task settings navigation
 * so the user can easily toggle the setting off if desired.
 */
class AccessibilitySessionManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "A11ySessionManager"

        @Volatile
        private var instance: AccessibilitySessionManager? = null

        fun getInstance(context: Context): AccessibilitySessionManager {
            return instance ?: synchronized(this) {
                instance ?: AccessibilitySessionManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private var currentSession: AccessibilitySession? = null

    fun startTemporarySession(taskId: String): AccessibilitySession {
        val session = AccessibilitySession(taskId = taskId, temporary = true)
        currentSession = session
        Log.i(TAG, "Started temporary accessibility session: ${session.sessionId} for task: $taskId")
        return session
    }

    fun hasActiveTemporarySession(): Boolean {
        return currentSession != null && !currentSession!!.isClosed && currentSession!!.temporary
    }

    fun closeSession() {
        currentSession?.isClosed = true
        Log.i(TAG, "Closed accessibility session: ${currentSession?.sessionId}")
        currentSession = null
    }

    /**
     * Called when a task finishes. If accessibility was temporarily requested,
     * offers the user the option to disable it in Android settings.
     */
    fun onTaskFinished(context: Context) {
        val session = currentSession ?: return
        if (session.temporary && !session.isClosed) {
            closeSession()
            // Deliver polite, non-intrusive prompt
            val voiceManager = VoiceManager.getInstance(context)
            voiceManager.speak(AccessibilityStateManager.PROMPT_POST_TASK_OFFER)
        }
    }
}
