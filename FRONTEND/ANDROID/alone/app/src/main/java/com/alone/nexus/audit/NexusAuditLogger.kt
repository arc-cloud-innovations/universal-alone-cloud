package com.alone.nexus.audit

import android.content.Context
import com.alone.nexus.model.AuditEvent
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class NexusAuditLogger private constructor(private val context: Context) {

    private val gson = Gson()
    private val logFile = File(context.filesDir, "alone_nexus_audit_log.json")
    private val events = CopyOnWriteArrayList<AuditEvent>()
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _auditEventsFlow = MutableStateFlow<List<AuditEvent>>(emptyList())
    val auditEventsFlow: StateFlow<List<AuditEvent>> = _auditEventsFlow.asStateFlow()

    init {
        loadEvents()
    }

    private fun loadEvents() {
        try {
            if (logFile.exists()) {
                val json = logFile.readText()
                val type = object : TypeToken<List<AuditEvent>>() {}.type
                val list: List<AuditEvent> = gson.fromJson(json, type) ?: emptyList()
                events.clear()
                events.addAll(list)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        _auditEventsFlow.value = events.toList().takeLast(100).reversed()
    }

    private fun saveEvents() {
        try {
            val list = events.takeLast(100)
            val json = gson.toJson(list)
            logFile.writeText(json)
            _auditEventsFlow.value = list.reversed()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun log(eventType: String, deviceId: String, deviceName: String, details: String) {
        val event = AuditEvent(
            eventType = eventType,
            deviceId = deviceId,
            deviceName = deviceName,
            details = details
        )
        events.add(event)
        saveEvents()

        try {
            scope.launch {
                val detailObj = JSONObject().apply {
                    put("deviceName", deviceName)
                    put("details", details)
                }
                com.alone.nexus.registry.SupabaseDeviceManager.getInstance(context).logDeviceSecurityEvent(
                    action = eventType.lowercase(),
                    status = if (eventType.contains("FAILED", ignoreCase = true) || eventType.contains("ERROR", ignoreCase = true)) "failure" else "success",
                    targetDeviceId = deviceId,
                    eventCategory = "pairing",
                    severity = if (eventType.contains("FAILED", ignoreCase = true)) "warning" else "info",
                    details = detailObj
                )
            }
        } catch (_: Exception) {}
    }

    fun getRecentEvents(limit: Int = 50): List<AuditEvent> {
        return events.takeLast(limit).reversed()
    }

    fun clearLog() {
        events.clear()
        saveEvents()
    }

    companion object {
        @Volatile
        private var INSTANCE: NexusAuditLogger? = null

        fun getInstance(context: Context): NexusAuditLogger {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NexusAuditLogger(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
