package com.alone.security

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * Descriptor for an application protected from automated UI interference.
 */
data class ProtectedApplication(
    val packageName: String,
    val category: SensitiveAppCategory,
    val enabled: Boolean = true,
    val description: String = ""
)

/**
 * Registry of sensitive banking, payment, wallet, credential, and security applications.
 * Integrates directly with [SensitiveAppDetector].
 */
class ProtectedApplicationRegistry private constructor(private val context: Context) {

    companion object {
        @Volatile
        private var instance: ProtectedApplicationRegistry? = null

        fun getInstance(context: Context): ProtectedApplicationRegistry {
            return instance ?: synchronized(this) {
                instance ?: ProtectedApplicationRegistry(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val detector = SensitiveAppDetector.getInstance(context)
    private val registeredApps = ConcurrentHashMap<String, ProtectedApplication>()

    init {
        // Pre-register canonical protected applications
        val defaults = listOf(
            ProtectedApplication("com.google.android.apps.nbu.paisa.user", SensitiveAppCategory.PAYMENT, description = "Google Pay"),
            ProtectedApplication("com.phonepe.app", SensitiveAppCategory.PAYMENT, description = "PhonePe"),
            ProtectedApplication("net.one97.paytm", SensitiveAppCategory.PAYMENT, description = "Paytm"),
            ProtectedApplication("in.org.npci.upiapp", SensitiveAppCategory.PAYMENT, description = "BHIM UPI"),
            ProtectedApplication("com.paypal.android.p2pmobile", SensitiveAppCategory.PAYMENT, description = "PayPal"),
            ProtectedApplication("com.chase.sig.android", SensitiveAppCategory.BANKING, description = "Chase"),
            ProtectedApplication("com.infonow.bofa", SensitiveAppCategory.BANKING, description = "Bank of America"),
            ProtectedApplication("com.wf.wellsfargomobile", SensitiveAppCategory.BANKING, description = "Wells Fargo"),
            ProtectedApplication("com.sbi.lotusintouch", SensitiveAppCategory.BANKING, description = "YONO SBI"),
            ProtectedApplication("com.msf.kbank.mobile", SensitiveAppCategory.BANKING, description = "Kotak Bank"),
            ProtectedApplication("com.csam.icici.bank.imobile", SensitiveAppCategory.BANKING, description = "ICICI iMobile"),
            ProtectedApplication("com.snapwork.hdfc", SensitiveAppCategory.BANKING, description = "HDFC Bank"),
            ProtectedApplication("com.axis.mobile", SensitiveAppCategory.BANKING, description = "Axis Mobile"),
            ProtectedApplication("com.google.android.apps.authenticator2", SensitiveAppCategory.AUTHENTICATOR, description = "Google Authenticator"),
            ProtectedApplication("com.authy.authy", SensitiveAppCategory.AUTHENTICATOR, description = "Authy 2FA"),
            ProtectedApplication("com.x8bit.bitwarden", SensitiveAppCategory.PASSWORD_MANAGER, description = "Bitwarden"),
            ProtectedApplication("com.onepassword.android", SensitiveAppCategory.PASSWORD_MANAGER, description = "1Password")
        )
        for (app in defaults) {
            registeredApps[app.packageName.lowercase()] = app
        }
    }

    fun isProtected(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val pkgLower = packageName.lowercase()
        return registeredApps.containsKey(pkgLower) || detector.isSensitive(pkgLower)
    }

    fun getProtectedApp(packageName: String?): ProtectedApplication? {
        if (packageName.isNullOrBlank()) return null
        val pkgLower = packageName.lowercase()
        val app = registeredApps[pkgLower]
        if (app != null) return app

        val category = detector.getCategory(pkgLower) ?: return null
        return ProtectedApplication(
            packageName = packageName,
            category = category,
            enabled = true,
            description = "Protected $category app"
        )
    }

    fun registerApp(app: ProtectedApplication) {
        registeredApps[app.packageName.lowercase()] = app
    }
}
