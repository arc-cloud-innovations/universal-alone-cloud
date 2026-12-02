package com.alone.wakeword

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log

/**
 * WakeWordService — intentionally disabled.
 *
 * ALONE uses on-demand mic activation only. The microphone must NEVER be held
 * open in background. This service immediately stops itself to prevent the
 * persistent green microphone indicator in the Android status bar.
 *
 * Activation flow:
 *   User taps mic button → controller.enableMicForOneCommand() → activateCommandListening()
 *   OR
 *   System Android assistant gesture → AloneAssistantActivity / AloneVoiceInteractionSession
 */
class WakeWordService : Service() {

    companion object {
        private const val TAG = "WakeWordService"
        const val ACTION_START = "com.alone.action.START_SERVICE"
        const val ACTION_STOP  = "com.alone.action.STOP_SERVICE"
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "WakeWordService onStartCommand — background mic disabled. Stopping immediately.")
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
