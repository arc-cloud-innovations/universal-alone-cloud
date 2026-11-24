package com.alone.agent

import android.app.Service
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground Service coordinating autonomous background execution safely (Sections 44 & 45).
 */
class AloneAgentService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var notificationManager: AgentNotification
    private lateinit var agentGateway: AgentGateway

    override fun onCreate() {
        super.onCreate()
        notificationManager = AgentNotification(this)
        agentGateway = AgentGateway(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val goal = intent?.getStringExtra("EXTRA_GOAL") ?: "Autonomous task"

        val notification = notificationManager.buildNotification(goal, "Executing...")
        startForeground(AgentNotification.NOTIFICATION_ID, notification)

        serviceScope.launch {
            agentGateway.createAndRunTask(goal)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
