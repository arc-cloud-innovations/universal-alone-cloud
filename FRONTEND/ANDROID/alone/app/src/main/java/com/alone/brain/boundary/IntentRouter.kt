package com.alone.brain.boundary

import android.content.Context
import android.util.Log
import com.alone.actions.ActionResult
import com.alone.agent.app.AppIntelligenceAgent
import com.alone.agent.app.youtube.YouTubeAppAgent
import com.alone.agent.device.DeviceControlAgent
import com.alone.agent.device.DeviceIntelligenceAgent
import com.alone.agent.device.control.DeviceAction
import com.alone.brain.StructuredIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 15.1 Core Architecture Boundary — Intent Router
 *
 * Routes validated intents to the specific agent layer:
 * - Device Intelligence Agent (device info, battery, RAM, storage, hardware)
 * - App Intelligence Agent (current app, UI context, semantic controls, YouTube agent)
 * - Device Control Agent (settings, app launch, device toggles)
 *
 * Enforces:
 * Mistral = THINK / UNDERSTAND
 * Android Agent = EXECUTE / COLLECT
 * Android APIs = ACCESS
 * Workspace = STORE
 * ALONE = ORCHESTRATE
 */
class IntentRouter(
    private val context: Context,
    val deviceIntelligenceAgent: DeviceIntelligenceAgent = DeviceIntelligenceAgent(context),
    val appIntelligenceAgent: AppIntelligenceAgent = AppIntelligenceAgent(context),
    val deviceControlAgent: DeviceControlAgent = DeviceControlAgent(context),
    val youTubeAppAgent: YouTubeAppAgent = YouTubeAppAgent(context, appIntelligenceAgent),
    val actionValidator: ActionValidator = ActionValidator(context, deviceIntelligenceAgent = deviceIntelligenceAgent)
) {

    companion object {
        private const val TAG = "IntentRouter"
    }

    suspend fun route(intent: StructuredIntent): ActionResult = withContext(Dispatchers.Default) {
        Log.i(TAG, "Routing intent: ${intent.intent} (target: ${intent.target})")

        // 1. Enforce Action Validation Boundary (15.18)
        val validation = actionValidator.validateIntent(intent)
        if (!validation.isValid) {
            Log.w(TAG, "Intent validation failed at stage ${validation.stage}: ${validation.reason}")
            return@withContext ActionResult(
                success = false,
                action = intent.intent,
                message = validation.reason ?: "Action rejected by security boundary."
            )
        }

        // 2. Dispatch to designated agent layer
        when (intent.intent.uppercase()) {
            // === Device Intelligence Boundary ===
            "BATTERY_INFO" -> handleBatteryInfo()
            "SYSTEM_INFO", "DEVICE_INFO" -> handleDeviceInfo()
            "STORAGE_INFO" -> handleStorageInfo()
            "RAM_INFO" -> handleRamInfo()
            "LIST_APPLICATIONS" -> {
                val type = (intent.parameters["type"] as? String) ?: intent.target ?: "all"
                handleListApplications(type)
            }

            // === App Intelligence Boundary ===
            "YOUTUBE_SEARCH" -> {
                val query = intent.target ?: (intent.parameters["query"] as? String) ?: ""
                youTubeAppAgent.searchYouTube(query)
            }
            "SCREEN_READ", "SCREEN_QUERY" -> {
                val screenCtx = appIntelligenceAgent.extractScreenContext()
                if (screenCtx != null) {
                    val preview = screenCtx.visibleControls.take(5).joinToString(", ")
                    ActionResult(
                        success = true,
                        action = "SCREEN_READ",
                        message = "You are currently in ${screenCtx.packageName}. Visible options: $preview."
                    )
                } else {
                    ActionResult(
                        success = false,
                        action = "SCREEN_READ",
                        message = "Accessibility service is not active. Enable ALONE in Accessibility settings to read screen context."
                    )
                }
            }
            "APP_CONTROL" -> {
                val controlLabel = intent.target ?: (intent.parameters["label"] as? String) ?: ""
                val clicked = appIntelligenceAgent.clickSemanticControl(controlLabel)
                ActionResult(
                    success = clicked,
                    action = "APP_CONTROL",
                    message = if (clicked) "Clicked \"$controlLabel\"." else "Could not find \"$controlLabel\" on screen."
                )
            }

            // === Device Control Boundary ===
            "OPEN_AND_SEARCH", "APP_SEARCH", "YOUTUBE_SEARCH" -> {
                val q = (intent.parameters["query"] as? String) ?: intent.target ?: intent.raw_text
                val app = (intent.parameters["app"] as? String) ?: (if (intent.target != q) intent.target else null) ?: if (intent.intent == "YOUTUBE_SEARCH") "YouTube" else "Google"
                val res = com.alone.actions.OpenAppAction(context).executeSearch(app, q)
                ActionResult(
                    success = res.success,
                    action = "APP_SEARCH",
                    message = res.message,
                    targetPackage = res.targetPackage
                )
            }
            "OPEN_APPLICATION" -> {
                val target = intent.target ?: "Application"
                val query = intent.parameters["query"] as? String
                if (!query.isNullOrBlank()) {
                    val res = com.alone.actions.OpenAppAction(context).executeSearch(target, query)
                    ActionResult(
                        success = res.success,
                        action = "OPEN_AND_SEARCH",
                        message = res.message,
                        targetPackage = res.targetPackage
                    )
                } else if (target.contains(" search", ignoreCase = true) || target.contains(" and ", ignoreCase = true)) {
                    val res = com.alone.actions.OpenAppAction(context).execute(target)
                    ActionResult(
                        success = res.success,
                        action = res.action,
                        message = res.message,
                        targetPackage = res.targetPackage
                    )
                } else {
                    val app = deviceIntelligenceAgent.findAppByName(target)
                    if (app != null) {
                        val res = deviceControlAgent.launchApplication(app.packageName)
                        ActionResult(
                            success = res.success,
                            action = "OPEN_APPLICATION",
                            message = res.message,
                            targetPackage = app.packageName
                        )
                    } else {
                        // Fallback to OpenAppAction package lookup
                        val res = com.alone.actions.OpenAppAction(context).execute(target)
                        ActionResult(
                            success = res.success,
                            action = "OPEN_APPLICATION",
                            message = res.message,
                            targetPackage = res.targetPackage
                        )
                    }
                }
            }
            "FLASHLIGHT_CONTROL" -> {
                val enable = intent.target?.uppercase() == "ON"
                val res = deviceControlAgent.executeDeviceAction(DeviceAction.SetFlashlight(enable))
                ActionResult(
                    success = res.success,
                    action = "FLASHLIGHT_CONTROL",
                    message = res.message
                )
            }
            "OPEN_SETTINGS" -> {
                val res = deviceControlAgent.executeDeviceAction(DeviceAction.OpenSettings)
                ActionResult(success = res.success, action = "OPEN_SETTINGS", message = res.message)
            }
            "OPEN_WIFI" -> {
                val res = deviceControlAgent.executeDeviceAction(DeviceAction.OpenWifiSettings)
                ActionResult(success = res.success, action = "OPEN_WIFI", message = res.message)
            }
            "OPEN_BLUETOOTH" -> {
                val res = deviceControlAgent.executeDeviceAction(DeviceAction.OpenBluetoothSettings)
                ActionResult(success = res.success, action = "OPEN_BLUETOOTH", message = res.message)
            }
            "OPEN_BATTERY_SETTINGS" -> {
                val res = deviceControlAgent.executeDeviceAction(DeviceAction.OpenBatterySettings)
                ActionResult(success = res.success, action = "OPEN_BATTERY_SETTINGS", message = res.message)
            }

            else -> {
                ActionResult(
                    success = false,
                    action = intent.intent,
                    message = "Unhandled intent: ${intent.intent}"
                )
            }
        }
    }

    private fun handleBatteryInfo(): ActionResult {
        val result = deviceIntelligenceAgent.getBatteryInfo()
        val battery = result.data
        return if (battery?.percentage != null) {
            val chargeText = if (battery.isCharging) " and currently charging via ${battery.powerSource}" else ""
            ActionResult(
                success = true,
                action = "BATTERY_INFO",
                message = "Your battery is at ${battery.percentage}%$chargeText."
            )
        } else {
            ActionResult(
                success = false,
                action = "BATTERY_INFO",
                message = "Battery status is unavailable: ${result.reason ?: "unknown reason"}."
            )
        }
    }

    private fun handleDeviceInfo(): ActionResult {
        val dev = deviceIntelligenceAgent.getDeviceInfo().data
        return if (dev != null) {
            ActionResult(
                success = true,
                action = "DEVICE_INFO",
                message = "Device: ${dev.manufacturer} ${dev.model}, running Android ${dev.osRelease} (API ${dev.sdkInt})."
            )
        } else {
            ActionResult(
                success = false,
                action = "DEVICE_INFO",
                message = "Device information is not available."
            )
        }
    }

    private fun handleStorageInfo(): ActionResult {
        val st = deviceIntelligenceAgent.getStorageInfo().data
        return if (st != null) {
            val totalGB = String.format(Locale.US, "%.1f", st.totalBytes / (1024.0 * 1024.0 * 1024.0))
            val availGB = String.format(Locale.US, "%.1f", st.availableBytes / (1024.0 * 1024.0 * 1024.0))
            ActionResult(
                success = true,
                action = "STORAGE_INFO",
                message = "Storage: ${availGB} GB available out of ${totalGB} GB total."
            )
        } else {
            ActionResult(
                success = false,
                action = "STORAGE_INFO",
                message = "Storage information is currently unavailable."
            )
        }
    }

    private fun handleRamInfo(): ActionResult {
        val mem = deviceIntelligenceAgent.getMemoryInfo().data
        return if (mem != null) {
            val totalGB = String.format(Locale.US, "%.1f", mem.totalRamBytes / (1024.0 * 1024.0 * 1024.0))
            val availGB = String.format(Locale.US, "%.1f", mem.availableRamBytes / (1024.0 * 1024.0 * 1024.0))
            ActionResult(
                success = true,
                action = "RAM_INFO",
                message = "RAM: ${availGB} GB available out of ${totalGB} GB total."
            )
        } else {
            ActionResult(
                success = false,
                action = "RAM_INFO",
                message = "Memory information is currently unavailable."
            )
        }
    }

    private fun handleListApplications(type: String): ActionResult {
        val discoveryResult = deviceIntelligenceAgent.getDiscoveredApplications()
        val allDiscovered = discoveryResult.data ?: emptyList()

        val filteredApps = when (type.lowercase()) {
            "system" -> deviceIntelligenceAgent.getSystemApplications()
            "user" -> deviceIntelligenceAgent.getUserApplications()
            "launchable" -> deviceIntelligenceAgent.getLaunchableApplications()
            else -> allDiscovered
        }

        if (filteredApps.isEmpty()) {
            val limitationNotice = if (discoveryResult.status == com.alone.agent.device.model.DataStatus.LIMITED) {
                " Note: ${discoveryResult.reason ?: "Android package visibility limits application discovery."}"
            } else ""
            return ActionResult(
                success = true,
                action = "LIST_APPLICATIONS",
                message = "No ${type.lowercase()} applications were found.$limitationNotice"
            )
        }

        val appNames = filteredApps
            .map { it.label }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

        val sampleLimit = 20
        val sample = appNames.take(sampleLimit).joinToString(", ")
        val remainder = if (appNames.size > sampleLimit) " and ${appNames.size - sampleLimit} more" else ""

        val typeLabel = when (type.lowercase()) {
            "system" -> "system"
            "user" -> "user"
            "launchable" -> "launchable"
            else -> "installed"
        }

        val limitationNotice = if (discoveryResult.status == com.alone.agent.device.model.DataStatus.LIMITED) {
            " (limited by Android package visibility)"
        } else ""

        val message = "Found ${appNames.size} $typeLabel applications$limitationNotice: $sample$remainder."

        return ActionResult(
            success = true,
            action = "LIST_APPLICATIONS",
            message = message
        )
    }
}
