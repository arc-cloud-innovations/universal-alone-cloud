package com.alone.stone

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService
import com.alone.security.DefaultSecureScreenPolicy
import com.alone.security.RestrictedMode
import com.alone.security.RestrictedModeManager
import com.alone.security.SecureScreenPolicy
import com.alone.security.SensitiveAppDetector
import org.json.JSONObject

/**
 * Bridges Android platform and security state to Stone engine.
 * Ensures Stone is always aware when the environment is sensitive,
 * preventing Stone from planning unauthorized automation or extracting sensitive data.
 */
class StoneAndroidPolicyBridge(
    private val context: Context,
    private val sensitiveAppDetector: SensitiveAppDetector = SensitiveAppDetector.getInstance(context),
    private val restrictedModeManager: RestrictedModeManager = RestrictedModeManager.getInstance(context),
    private val secureScreenPolicy: SecureScreenPolicy = DefaultSecureScreenPolicy(context)
) {

    fun getStoneSecurityContext(): Map<String, Any> {
        val currentPkg = AloneAccessibilityService.instance?.currentForegroundPackage ?: ""
        val isSensitive = sensitiveAppDetector.isSensitive(currentPkg)
        val category = sensitiveAppDetector.getCategory(currentPkg)?.name ?: "STANDARD"
        val isRestricted = restrictedModeManager.currentMode == RestrictedMode.SENSITIVE_APP || isSensitive

        return mapOf(
            "foreground_package" to currentPkg,
            "app_category" to category,
            "restricted_mode" to isRestricted,
            "screen_reading_allowed" to secureScreenPolicy.canReadScreen(currentPkg),
            "vision_allowed" to secureScreenPolicy.canUseVision(currentPkg),
            "accessibility_actions_allowed" to !isRestricted,
            "sensitive_data_processing" to false
        )
    }

    fun getStoneSecurityContextJson(): String {
        val map = getStoneSecurityContext()
        return JSONObject(map).toString()
    }
}
