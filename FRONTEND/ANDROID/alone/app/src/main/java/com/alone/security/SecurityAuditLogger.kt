package com.alone.security

import android.content.Context
import android.util.Log
import com.alone.android.control.AndroidCapability
import com.alone.android.control.AndroidActionRisk
import java.util.concurrent.ConcurrentLinkedQueue

data class SecurityAuditEntry(
    val timestamp: Long = System.currentTimeMillis(),
    val actionType: String,
    val capability: AndroidCapability,
    val risk: AndroidActionRisk,
    val decision: String,
    val reason: String
)

/**
 * Audit Logger for device control actions and capability decisions.
 * Guarantees zero leakage of user data, secrets, PINs, or screen contents.
 */
class SecurityAuditLogger private constructor(private val context: Context) {

    companion object {
        private const val TAG = "SecurityAudit"

        @Volatile
        private var instance: SecurityAuditLogger? = null

        fun getInstance(context: Context): SecurityAuditLogger {
            return instance ?: synchronized(this) {
                instance ?: SecurityAuditLogger(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val auditHistory = ConcurrentLinkedQueue<SecurityAuditEntry>()
    private val MAX_HISTORY = 100

    fun logAction(
        actionType: String,
        capability: AndroidCapability,
        risk: AndroidActionRisk,
        decision: String,
        reason: String
    ) {
        val entry = SecurityAuditEntry(
            actionType = SensitiveContentSanitizer.sanitize(actionType),
            capability = capability,
            risk = risk,
            decision = decision,
            reason = SensitiveContentSanitizer.sanitize(reason)
        )
        auditHistory.add(entry)
        while (auditHistory.size > MAX_HISTORY) {
            auditHistory.poll()
        }
        Log.i(TAG, "AUDIT: action=${entry.actionType} capability=${entry.capability} risk=${entry.risk} decision=${entry.decision} reason=${entry.reason}")
    }

    fun getRecentAudits(): List<SecurityAuditEntry> = auditHistory.toList()
}
