package com.alone.security

import android.util.Log

enum class ActionRiskLevel {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

/**
 * Enforces security boundaries, risk classification, and confirmation requirements.
 */
object CommandPolicy {
    private val DANGEROUS_ACTIONS = setOf(
        "DELETE_FILE",
        "FACTORY_RESET",
        "SHUTDOWN",
        "MAKE_PAYMENT",
        "SEND_SMS",
        "MODIFY_SYSTEM_SETTINGS",
        "INSTALL_PACKAGE"
    )

    private val MEDIUM_RISK_ACTIONS = setOf(
        "CLOSE_APPLICATION",
        "TOGGLE_BLUETOOTH",
        "TOGGLE_WIFI",
        "READ_FILE"
    )

    fun requiresConfirmation(action: String): Boolean {
        return DANGEROUS_ACTIONS.contains(action.uppercase())
    }

    fun getRiskLevel(action: String): ActionRiskLevel {
        val upper = action.uppercase()
        return when {
            upper in DANGEROUS_ACTIONS -> ActionRiskLevel.CRITICAL
            upper in MEDIUM_RISK_ACTIONS -> ActionRiskLevel.MEDIUM
            else -> ActionRiskLevel.LOW
        }
    }
}

/**
 * Biometric / Interactive Confirmation delegate interface.
 */
typealias ConfirmationCallback = (confirmed: Boolean) -> Unit
typealias ConfirmationHandler = (action: String, riskLevel: ActionRiskLevel, onResult: ConfirmationCallback) -> Unit

object ConfirmationManager {
    private var customHandler: ConfirmationHandler? = null

    /**
     * Set a custom confirmation handler (e.g. BiometricPrompt or UI Modal dialog).
     */
    fun setConfirmationHandler(handler: ConfirmationHandler) {
        this.customHandler = handler
    }

    fun requestUserConfirmation(action: String, onConfirmed: (Boolean) -> Unit) {
        val risk = CommandPolicy.getRiskLevel(action)
        Log.w("ConfirmationManager", "Confirmation requested for action: $action (Risk: $risk)")

        customHandler?.let { handler ->
            handler(action, risk, onConfirmed)
            return
        }

        // Default secure behavior: Deny unconfirmed critical actions
        AuditLogger.log("CONFIRMATION_REJECTED", "No interactive confirmation handler set for critical action: $action")
        onConfirmed(false)
    }
}

data class AuditRecord(
    val timestamp: Long = System.currentTimeMillis(),
    val event: String,
    val details: String,
    val level: String = "INFO"
)

object AuditLogger {
    private const val TAG = "ALONE_AUDIT"
    private val memoryLog = mutableListOf<AuditRecord>()

    fun log(event: String, details: String, level: String = "INFO") {
        val record = AuditRecord(event = event, details = details, level = level)
        synchronized(memoryLog) {
            if (memoryLog.size >= 500) memoryLog.removeAt(0)
            memoryLog.add(record)
        }
        Log.i(TAG, "[AUDIT][$level] $event: $details")
    }

    fun getRecentAuditRecords(): List<AuditRecord> {
        return synchronized(memoryLog) { memoryLog.toList() }
    }
}
