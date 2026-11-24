package com.alone.calling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

/**
 * Listens for incoming phone state changes and triggers CallNotificationManager.
 */
class IncomingCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                @Suppress("DEPRECATION")
                val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                CallNotificationManager.onIncomingCallRinging(context, incomingNumber)
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                CallNotificationManager.onCallEndedOrIdle(context)
            }
        }
    }
}

