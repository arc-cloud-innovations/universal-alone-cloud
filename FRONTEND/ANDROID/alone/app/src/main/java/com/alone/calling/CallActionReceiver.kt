package com.alone.calling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles Answer / End Call actions from Call Notifications.
 */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CallNotificationManager.ACTION_ANSWER_CALL -> CallNotificationManager.answerCall(context)
            CallNotificationManager.ACTION_END_CALL -> CallNotificationManager.endCall(context)
        }
    }
}

