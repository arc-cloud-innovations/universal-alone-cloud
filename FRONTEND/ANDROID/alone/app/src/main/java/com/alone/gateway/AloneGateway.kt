package com.alone.gateway

import android.content.Context
import com.alone.device.DeviceAction
import com.alone.device.DeviceActionType
import com.alone.device.DeviceController
import com.alone.device.DeviceState
import com.alone.device.RiskLevel
import com.alone.stone.gateway.DefaultStoneGateway
import com.alone.stone.gateway.RequestSource
import com.alone.stone.gateway.ResponseType
import com.alone.stone.gateway.ScreenContext
import com.alone.stone.gateway.StoneGateway
import com.alone.stone.gateway.StoneRequest
import com.alone.stone.gateway.StoneResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

data class AloneRequest(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val source: String = "CHAT",
    val conversationId: String? = null,
    val userId: String? = null
)

data class AloneResponse(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val type: String = "TEXT",
    val verified: Boolean = true,
    val executedActions: List<String> = emptyList(),
    val requiresConfirmation: Boolean = false,
    val taskId: String? = null
)

data class AloneTask(
    val taskId: String = UUID.randomUUID().toString(),
    val title: String,
    val goal: String
)

data class AloneTaskResult(
    val taskId: String,
    val success: Boolean,
    val summary: String,
    val actionsExecuted: Int
)

data class AloneState(
    val isReady: Boolean = true,
    val currentApp: String? = null,
    val batteryPct: Int? = null,
    val accessibilityActive: Boolean = false,
    val deviceState: DeviceState? = null
)

/**
 * Top-level Gateway for ALONE Digital Assistant (Section 4).
 * Orchestrates user inputs through Stone intelligence and dispatches device actions to Android Control Layer.
 */
interface AloneGateway {
    suspend fun sendMessage(request: AloneRequest): AloneResponse
    suspend fun executeTask(task: AloneTask): AloneTaskResult
    suspend fun cancelTask(taskId: String)
    suspend fun confirmTask(taskId: String)
    suspend fun getCurrentState(): AloneState
}

/**
 * Default implementation of AloneGateway binding StoneGateway and DeviceController (Section 4, 53).
 */
class DefaultAloneGateway(
    private val context: Context,
    val stoneGateway: StoneGateway = DefaultStoneGateway(context),
    val deviceController: DeviceController = DeviceController(context)
) : AloneGateway {

    override suspend fun sendMessage(request: AloneRequest): AloneResponse = withContext(Dispatchers.Default) {
        val currentDeviceState = deviceController.getDeviceState()

        val reqSource = try {
            RequestSource.valueOf(request.source.uppercase())
        } catch (e: Exception) {
            RequestSource.CHAT
        }

        val stoneReq = StoneRequest(
            requestId = request.id,
            userId = request.userId,
            conversationId = request.conversationId,
            input = request.text,
            source = reqSource,
            screenContext = ScreenContext(
                packageName = currentDeviceState.packageName,
                appName = currentDeviceState.packageName
            )
        )

        // 1. Process via Stone Intelligence Core
        val stoneRes: StoneResponse = stoneGateway.process(stoneReq)

        // 2. Execute Approved Android Actions via Device Control Layer
        val executedActionNames = mutableListOf<String>()
        var allVerified = true

        for (action in stoneRes.actions) {
            val deviceActionType = mapToDeviceActionType(action.type)
            val riskLevel = try {
                RiskLevel.valueOf(action.risk.uppercase())
            } catch (e: Exception) {
                RiskLevel.LOW_RISK
            }

            val deviceAction = DeviceAction(
                actionId = action.actionId,
                type = deviceActionType,
                target = action.target,
                arguments = action.arguments,
                risk = riskLevel,
                requiresConfirmation = action.requiresConfirmation
            )

            val observation = deviceController.executeAction(deviceAction)
            executedActionNames.add("${action.type}(${action.target ?: ""})")
            if (!observation.success) {
                allVerified = false
            }
        }

        // 3. Return final ALONE response
        val responseText = if (stoneRes.actions.isNotEmpty() && !allVerified) {
            "${stoneRes.text ?: "I attempted that action"}, but verification indicated it did not complete fully."
        } else {
            stoneRes.text ?: "Action completed."
        }

        AloneResponse(
            id = stoneRes.responseId,
            text = responseText,
            type = stoneRes.type.name,
            verified = allVerified,
            executedActions = executedActionNames,
            requiresConfirmation = stoneRes.requiresConfirmation,
            taskId = stoneRes.taskId
        )
    }

    override suspend fun executeTask(task: AloneTask): AloneTaskResult = withContext(Dispatchers.Default) {
        val res = sendMessage(AloneRequest(text = task.goal, source = "AUTOMATION"))
        AloneTaskResult(
            taskId = task.taskId,
            success = res.verified,
            summary = res.text,
            actionsExecuted = res.executedActions.size
        )
    }

    override suspend fun cancelTask(taskId: String) {
        // Safe cancellation
    }

    override suspend fun confirmTask(taskId: String) {
        // Confirmation handling
    }

    override suspend fun getCurrentState(): AloneState {
        val dev = deviceController.getDeviceState()
        return AloneState(
            isReady = true,
            currentApp = dev.packageName,
            batteryPct = dev.batteryLevel,
            accessibilityActive = dev.accessibilityActive,
            deviceState = dev
        )
    }

    private fun mapToDeviceActionType(typeStr: String): DeviceActionType {
        return when (typeStr.uppercase()) {
            "OPEN_APP" -> DeviceActionType.OPEN_APP
            "CLOSE_APP" -> DeviceActionType.CLOSE_APP
            "CLICK" -> DeviceActionType.CLICK
            "TYPE" -> DeviceActionType.TYPE
            "SCROLL" -> DeviceActionType.SCROLL
            "SWIPE" -> DeviceActionType.SWIPE
            "BACK" -> DeviceActionType.BACK
            "HOME" -> DeviceActionType.HOME
            "RECENTS" -> DeviceActionType.RECENTS
            "OPEN_SETTINGS" -> DeviceActionType.OPEN_SETTINGS
            "OPEN_NOTIFICATIONS" -> DeviceActionType.OPEN_NOTIFICATIONS
            "SET_VOLUME" -> DeviceActionType.SET_VOLUME
            "SET_BRIGHTNESS" -> DeviceActionType.SET_BRIGHTNESS
            "READ_SCREEN" -> DeviceActionType.READ_SCREEN
            else -> DeviceActionType.OPEN_APP
        }
    }
}
