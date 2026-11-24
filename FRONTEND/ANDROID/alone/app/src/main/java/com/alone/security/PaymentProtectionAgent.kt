package com.alone.security

import android.content.Context
import android.util.Log
import com.alone.accessibility.UiNodeInfo

enum class PaymentProtectionMode {
    INACTIVE,
    ACTIVE,
    STRICT
}

/**
 * Payment Protection Agent.
 * Protects financial, payment, and security applications from automated Accessibility interference.
 * Detects sensitive UI controls (PIN, OTP, CVV, Password, Payment confirmation) and strictly halts automation.
 */
class PaymentProtectionAgent private constructor(private val context: Context) {

    companion object {
        private const val TAG = "PaymentProtectionAgent"

        private val SENSITIVE_UI_KEYWORDS = listOf(
            "pin", "password", "passcode", "otp", "cvv", "cvc",
            "card number", "security code", "biometric", "fingerprint",
            "authentication", "confirm payment", "approve payment",
            "pay now", "transaction confirmation", "enter upi pin",
            "enter mpin", "verify transaction"
        )

        @Volatile
        private var instance: PaymentProtectionAgent? = null

        fun getInstance(context: Context): PaymentProtectionAgent {
            return instance ?: synchronized(this) {
                instance ?: PaymentProtectionAgent(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val registry = ProtectedApplicationRegistry.getInstance(context)

    @Volatile
    var mode: PaymentProtectionMode = PaymentProtectionMode.STRICT

    /**
     * Inspects active foreground package and visible UI nodes to determine if automation is safe.
     */
    fun isAutomationPermitted(packageName: String?, visibleNodes: List<UiNodeInfo> = emptyList()): Boolean {
        if (mode == PaymentProtectionMode.INACTIVE) {
            return true
        }

        // 1. Protected Application Foreground Check
        if (registry.isProtected(packageName)) {
            Log.w(TAG, "Automation blocked: Application '$packageName' is registered as protected financial/security app.")
            return false
        }

        // 2. Sensitive UI Content Detection
        if (containsSensitiveUiContent(visibleNodes)) {
            Log.w(TAG, "Automation blocked: Sensitive payment/authentication UI elements detected on screen.")
            return false
        }

        return true
    }

    /**
     * Checks if any visible UI node contains sensitive security, credential, or payment terms.
     */
    fun containsSensitiveUiContent(nodes: List<UiNodeInfo>): Boolean {
        for (node in nodes) {
            val text = (node.text ?: "").lowercase()
            val desc = (node.contentDescription ?: "").lowercase()
            val id = (node.viewIdResourceName ?: "").lowercase()

            for (kw in SENSITIVE_UI_KEYWORDS) {
                if (text.contains(kw) || desc.contains(kw) || id.contains(kw)) {
                    Log.d(TAG, "Detected sensitive UI token '$kw' in node (id=$id, text=$text)")
                    return true
                }
            }

            // Check if password field
            if (node.isEditable && (node.className?.contains("password", ignoreCase = true) == true || id.contains("password"))) {
                return true
            }
        }
        return false
    }

    /**
     * Generates structured diagnostic state for STONE.
     */
    fun getSecurityReport(packageName: String?, nodes: List<UiNodeInfo> = emptyList()): Map<String, Any> {
        val isProtected = registry.isProtected(packageName)
        val hasSensitiveUi = containsSensitiveUiContent(nodes)
        val permitted = isAutomationPermitted(packageName, nodes)

        return mapOf(
            "security_state" to if (isProtected || hasSensitiveUi) "PROTECTED_APP_ACTIVE" else "SECURE",
            "accessibility_automation" to if (permitted) "PERMITTED" else "BLOCKED",
            "protection_mode" to mode.name,
            "target_package" to (packageName ?: "unknown")
        )
    }
}
