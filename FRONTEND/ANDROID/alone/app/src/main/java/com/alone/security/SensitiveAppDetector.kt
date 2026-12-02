package com.alone.security

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * Universal sensitive application detector.
 * Identifies banking, payment, credential, health, and security apps.
 * Centralized, extensible, and pattern-based.
 */
class SensitiveAppDetector private constructor(private val context: Context) {

    companion object {
        @Volatile
        private var instance: SensitiveAppDetector? = null

        fun getInstance(context: Context): SensitiveAppDetector {
            return instance ?: synchronized(this) {
                instance ?: SensitiveAppDetector(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val customRules = ConcurrentHashMap<String, SensitiveAppRule>()

    // Keywords mapped to SensitiveAppCategory
    private val categoryKeywordPatterns: Map<SensitiveAppCategory, List<String>> = mapOf(
        SensitiveAppCategory.BANKING to listOf(
            "bank", "banking", "bajaj", "finserv", "bfl", "experia", "sbi", "yono", "icici", "imobile",
            "hdfc", "axis", "kotak", "pnb", "canara", "idfc", "indusind", "rbl",
            "federal", "unionbank", "baroda", "chase", "wellsfargo", "citi", "santander",
            "hsbc", "barclays", "lloyds", "nab", "westpac", "commbank", "scotia", "rbc"
        ),
        SensitiveAppCategory.PAYMENT to listOf(
            "pay", "paytm", "phonepe", "bhim", "upi", "gpay", "tez", "paisa", "paypal",
            "venmo", "cashapp", "zelle", "revolut", "mobikwik", "freecharge", "payzapp", "postpe"
        ),
        SensitiveAppCategory.FINANCE to listOf(
            "finance", "zerodha", "kite", "groww", "upstox", "angelone", "dhan", "robinhood",
            "fidelity", "vanguard", "coinbase", "binance", "kraken", "etoro", "webull", "cred", "navi"
        ),
        SensitiveAppCategory.PASSWORD_MANAGER to listOf(
            "bitwarden", "1password", "onepassword", "lastpass", "dashlane", "keepass", "nordpass", "keeper", "roboform"
        ),
        SensitiveAppCategory.AUTHENTICATOR to listOf(
            "authenticator", "authy", "duo", "yubico", "yubikey", "2fa", "otp", "totp"
        ),
        SensitiveAppCategory.CREDENTIALS to listOf(
            "keychain", "credentials", "wallet", "crypto"
        ),
        SensitiveAppCategory.HEALTH to listOf(
            "mychart", "epic", "practo", "healthhub", "nhs", "medicare"
        ),
        SensitiveAppCategory.SYSTEM_SECURITY to listOf(
            "security", "antivirus", "malware", "defender", "knox", "applock"
        )
    )

    fun registerRule(rule: SensitiveAppRule) {
        customRules[rule.packageName.lowercase()] = rule
    }

    fun isSensitive(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val lower = packageName.lowercase()

        // 1. Check custom explicit rules
        if (customRules.containsKey(lower)) {
            return true
        }

        // 2. Check pattern matches across all categories
        for ((_, keywords) in categoryKeywordPatterns) {
            if (keywords.any { lower.contains(it) }) {
                return true
            }
        }
        return false
    }

    fun getCategory(packageName: String?): SensitiveAppCategory? {
        if (packageName.isNullOrBlank()) return null
        val lower = packageName.lowercase()

        // Check custom rule first
        customRules[lower]?.let { return it.category }

        for ((category, keywords) in categoryKeywordPatterns) {
            if (keywords.any { lower.contains(it) }) {
                return category
            }
        }
        return null
    }

    fun getRule(packageName: String?): SensitiveAppRule {
        if (packageName.isNullOrBlank()) {
            return SensitiveAppRule(
                packageName = "",
                category = SensitiveAppCategory.UNKNOWN_SENSITIVE,
                restrictScreenReading = false,
                restrictAccessibilityActions = false,
                restrictVision = false,
                restrictTextExtraction = false
            )
        }
        val lower = packageName.lowercase()
        customRules[lower]?.let { return it }

        val category = getCategory(packageName) ?: SensitiveAppCategory.UNKNOWN_SENSITIVE
        val isSens = isSensitive(packageName)
        return SensitiveAppRule(
            packageName = packageName,
            category = category,
            restrictScreenReading = isSens,
            restrictAccessibilityActions = isSens,
            restrictVision = isSens,
            restrictTextExtraction = isSens
        )
    }
}
