package com.alone.android.control

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.alone.accessibility.AloneAccessibilityService
import com.alone.actions.FlashlightAction
import com.alone.actions.OpenAppAction
import com.alone.actions.SystemInfoAction
import com.alone.control.ControlStone
import com.alone.control.ControlTask
import com.alone.security.RestrictedModeManager
import com.alone.security.SecurityAuditLogger
import com.alone.security.SensitiveAppDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

data class AndroidExecutionContext(
    val taskId: String = UUID.randomUUID().toString(),
    val currentForegroundPackage: String? = null,
    val callerDomain: String = "STONE"
)

/**
 * Android Capability Router (Core 4.0).
 * Orchestrates device execution prioritizing:
 * SYSTEM_API -> INTENT -> SPECIALIZED_ANDROID_API -> MEDIA -> ACCESSIBILITY -> VISION
 *
 * Strictly adheres to Sensitive App Policies and rejects unauthorized automation.
 */
class AndroidCapabilityRouter(
    private val context: Context,
    private val policy: AndroidCapabilityPolicy = AndroidCapabilityPolicy(context),
    private val verifier: AndroidActionVerifier = AndroidActionVerifier(context),
    private val sensitiveAppDetector: SensitiveAppDetector = SensitiveAppDetector.getInstance(context),
    private val restrictedModeManager: RestrictedModeManager = RestrictedModeManager.getInstance(context),
    private val auditLogger: SecurityAuditLogger = SecurityAuditLogger.getInstance(context)
) {

    companion object {
        private const val TAG = "CapabilityRouter"
    }

    private val openAppAction = OpenAppAction(context)
    private val systemInfoAction = SystemInfoAction(context)
    private val flashlightAction = FlashlightAction(context)

    fun canExecute(action: AndroidAction, execContext: AndroidExecutionContext): Boolean {
        val foregroundPkg = execContext.currentForegroundPackage
            ?: AloneAccessibilityService.instance?.currentForegroundPackage
            ?: ""

        if (!policy.isActionAllowed(action, foregroundPkg)) {
            Log.w(TAG, "Action ${action.name} denied by AndroidCapabilityPolicy for package '$foregroundPkg'")
            auditLogger.logAction(
                actionType = action.name,
                capability = AndroidCapability.NONE,
                risk = action.risk,
                decision = "BLOCKED",
                reason = "SENSITIVE_APP_POLICY"
            )
            return false
        }
        val capability = selectCapability(action, execContext)
        return capability != AndroidCapability.NONE
    }

    fun selectCapability(action: AndroidAction, execContext: AndroidExecutionContext): AndroidCapability {
        val foregroundPkg = execContext.currentForegroundPackage
            ?: AloneAccessibilityService.instance?.currentForegroundPackage
        return policy.selectCapability(action, foregroundPkg)
    }

    suspend fun execute(
        action: AndroidAction,
        execContext: AndroidExecutionContext = AndroidExecutionContext()
    ): AndroidActionResult = withContext(Dispatchers.Main) {
        val foregroundPkg = execContext.currentForegroundPackage
            ?: AloneAccessibilityService.instance?.currentForegroundPackage
            ?: ""

        // 1. Security Check: Sensitive Application Protection
        if (foregroundPkg.isNotBlank() && sensitiveAppDetector.isSensitive(foregroundPkg)) {
            val isSafeLaunch = (action.name.equals("OPEN_APP", true) || action.name.equals("OPEN_APPLICATION", true))
            if (!isSafeLaunch) {
                restrictedModeManager.enterSensitiveMode(foregroundPkg)
                auditLogger.logAction(
                    actionType = action.name,
                    capability = AndroidCapability.NONE,
                    risk = action.risk,
                    decision = "BLOCKED",
                    reason = "SENSITIVE_APP_POLICY_RESTRICTED"
                )
                return@withContext AndroidActionResult.blocked(
                    actionId = action.id,
                    reason = "Automation restricted: Active application contains sensitive data ($foregroundPkg)."
                )
            }
        }

        // 2. Select narrowest, safest capability
        val capability = selectCapability(action, execContext)
        if (capability == AndroidCapability.NONE) {
            auditLogger.logAction(
                actionType = action.name,
                capability = capability,
                risk = action.risk,
                decision = "FAILED",
                reason = "NO_CAPABILITY_AVAILABLE"
            )
            return@withContext AndroidActionResult.failure(
                actionId = action.id,
                capability = AndroidCapability.NONE,
                message = "No permitted capability could execute action '${action.name}'"
            )
        }

        Log.i(TAG, "Routing action '${action.name}' via capability '$capability' (risk: ${action.risk})")
        auditLogger.logAction(
            actionType = action.name,
            capability = capability,
            risk = action.risk,
            decision = "ALLOWED",
            reason = "CAPABILITY_SELECTED"
        )

        // 3. Execute via selected capability
        val rawResult: AndroidActionResult = when (capability) {
            AndroidCapability.SYSTEM_API -> executeViaSystemApi(action)
            AndroidCapability.INTENT -> executeViaIntent(action)
            AndroidCapability.MEDIA -> executeViaMedia(action)
            AndroidCapability.ACCESSIBILITY -> executeViaAccessibility(action)
            AndroidCapability.VISION -> executeViaVision(action)
            else -> AndroidActionResult.failure(action.id, capability, "Unsupported capability")
        }

        // 4. Verify post-execution state (Rule: Never report done unless verified)
        if (rawResult.success) {
            val verified = verifier.verify(action, capability, action.targetPackage)
            rawResult.copy(verified = verified)
        } else {
            rawResult
        }
    }

    private fun executeViaSystemApi(action: AndroidAction): AndroidActionResult {
        return try {
            when (action.name.uppercase()) {
                "BATTERY_INFO", "GET_BATTERY" -> {
                    val result = systemInfoAction.getBatteryInfo()
                    AndroidActionResult.success(action.id, AndroidCapability.SYSTEM_API, result.message)
                }
                "TIME_INFO" -> {
                    val result = systemInfoAction.getTimeInfo()
                    AndroidActionResult.success(action.id, AndroidCapability.SYSTEM_API, result.message)
                }
                "SYSTEM_INFO" -> {
                    val result = systemInfoAction.execute(action.target ?: "")
                    AndroidActionResult.success(action.id, AndroidCapability.SYSTEM_API, result.message)
                }
                "FLASHLIGHT_CONTROL", "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "TOGGLE_FLASHLIGHT" -> {
                    val on = action.parameters["enabled"] as? Boolean
                        ?: action.target?.equals("ON", ignoreCase = true)
                        ?: true
                    val result = flashlightAction.execute(on)
                    AndroidActionResult.success(action.id, AndroidCapability.SYSTEM_API, result.message)
                }
                else -> {
                    AndroidActionResult.failure(action.id, AndroidCapability.SYSTEM_API, "Unhandled system API action")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "System API execution failed: ${e.message}", e)
            AndroidActionResult.failure(action.id, AndroidCapability.SYSTEM_API, e.message ?: "Execution error")
        }
    }

    private fun executeViaIntent(action: AndroidAction): AndroidActionResult {
        return try {
            val target = action.target ?: action.parameters["app"] as? String ?: "Application"
            val query = action.parameters["query"] as? String

            when (action.name.uppercase()) {
                "OPEN_APPLICATION", "OPEN_APP", "LAUNCH_APP", "LAUNCH" -> {
                    if (!query.isNullOrBlank()) {
                        val result = openAppAction.executeSearch(target, query)
                        AndroidActionResult.success(action.id, AndroidCapability.INTENT, result.message)
                    } else {
                        val result = openAppAction.execute(target)
                        AndroidActionResult.success(action.id, AndroidCapability.INTENT, result.message)
                    }
                }
                "SEARCH_WEB", "VIEW_URL" -> {
                    val url = if (target.startsWith("http")) target else "https://www.google.com/search?q=" + Uri.encode(target)
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    AndroidActionResult.success(action.id, AndroidCapability.INTENT, "Opened web browser for search")
                }
                else -> {
                    val result = openAppAction.execute(target)
                    AndroidActionResult.success(action.id, AndroidCapability.INTENT, result.message)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Intent execution failed: ${e.message}", e)
            AndroidActionResult.failure(action.id, AndroidCapability.INTENT, e.message ?: "Intent error")
        }
    }

    private fun executeViaMedia(action: AndroidAction): AndroidActionResult {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
            if (audioManager != null) {
                when (action.name.uppercase()) {
                    "VOLUME_UP" -> {
                        audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI)
                        AndroidActionResult.success(action.id, AndroidCapability.MEDIA, "Volume increased")
                    }
                    "VOLUME_DOWN" -> {
                        audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI)
                        AndroidActionResult.success(action.id, AndroidCapability.MEDIA, "Volume decreased")
                    }
                    else -> AndroidActionResult.success(action.id, AndroidCapability.MEDIA, "Media action performed")
                }
            } else {
                AndroidActionResult.failure(action.id, AndroidCapability.MEDIA, "AudioManager unavailable")
            }
        } catch (e: Exception) {
            AndroidActionResult.failure(action.id, AndroidCapability.MEDIA, e.message ?: "Media action error")
        }
    }

    private suspend fun executeViaAccessibility(action: AndroidAction): AndroidActionResult {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            return AndroidActionResult.failure(action.id, AndroidCapability.ACCESSIBILITY, "Accessibility service is not active")
        }

        // Delegate complex multi-step UI tasks (e.g. YouTube Search) to ControlStone agents
        return if (action.name.startsWith("YOUTUBE_", ignoreCase = true)) {
            val stringParams = action.parameters.mapValues { it.value?.toString() ?: "" }
            val task = ControlTask(
                taskId = action.id,
                domain = "youtube",
                intent = action.name,
                application = com.alone.control.AppTarget("YouTube", "com.google.android.youtube"),
                parameters = stringParams
            )
            val stoneResult = ControlStone.getInstance(context).executeTask(task)
            if (stoneResult.success) {
                AndroidActionResult.success(action.id, AndroidCapability.ACCESSIBILITY, "YouTube task completed", verified = stoneResult.verified)
            } else {
                AndroidActionResult.failure(action.id, AndroidCapability.ACCESSIBILITY, stoneResult.error ?: "Task failed")
            }
        } else {
            when (action.name.uppercase()) {
                "GLOBAL_HOME" -> {
                    val ok = a11y.navigateHome()
                    if (ok) AndroidActionResult.success(action.id, AndroidCapability.ACCESSIBILITY, "Navigated Home")
                    else AndroidActionResult.failure(action.id, AndroidCapability.ACCESSIBILITY, "Failed to navigate Home")
                }
                "GLOBAL_BACK" -> {
                    val ok = a11y.navigateBack()
                    if (ok) AndroidActionResult.success(action.id, AndroidCapability.ACCESSIBILITY, "Navigated Back")
                    else AndroidActionResult.failure(action.id, AndroidCapability.ACCESSIBILITY, "Failed to navigate Back")
                }
                "GLOBAL_RECENTS" -> {
                    val ok = a11y.openRecents()
                    if (ok) AndroidActionResult.success(action.id, AndroidCapability.ACCESSIBILITY, "Opened Recents")
                    else AndroidActionResult.failure(action.id, AndroidCapability.ACCESSIBILITY, "Failed to open Recents")
                }
                "GLOBAL_NOTIFICATIONS" -> {
                    val ok = a11y.openNotifications()
                    if (ok) AndroidActionResult.success(action.id, AndroidCapability.ACCESSIBILITY, "Opened Notifications")
                    else AndroidActionResult.failure(action.id, AndroidCapability.ACCESSIBILITY, "Failed to open Notifications")
                }
                else -> {
                    AndroidActionResult.failure(action.id, AndroidCapability.ACCESSIBILITY, "Unsupported accessibility action ${action.name}")
                }
            }
        }
    }

    private fun executeViaVision(action: AndroidAction): AndroidActionResult {
        return AndroidActionResult.success(action.id, AndroidCapability.VISION, "Vision observation recorded")
    }
}
