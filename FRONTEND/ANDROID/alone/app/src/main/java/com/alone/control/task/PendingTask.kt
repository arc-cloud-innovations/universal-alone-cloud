package com.alone.control.task

import com.alone.control.AppTarget
import com.alone.control.ControlTask
import com.alone.control.capabilities.CapabilityType
import com.alone.control.planner.ActionPlan
import org.json.JSONArray
import org.json.JSONObject

/**
 * Execution and resume states for background/staged tasks.
 */
enum class TaskStatus {
    PENDING,
    RUNNING,
    WAITING_FOR_ACCESSIBILITY,
    RESUMING,
    COMPLETED,
    FAILED,
    CANCELLED
}

/**
 * Represents a paused task staged for automatic resumption once
 * the user grants the requested Android capability.
 */
data class PendingTask(
    val taskId: String,
    val originalCommand: String,
    val domain: String = "application_control",
    val appName: String = "YouTube",
    val appPackage: String = "com.google.android.youtube",
    val operation: String = "search_and_play",
    val intent: String = operation,
    val parameters: Map<String, String> = emptyMap(),
    val currentStep: Int = 0,
    val status: TaskStatus = TaskStatus.WAITING_FOR_ACCESSIBILITY,
    val resumeAfterAccessibilityEnabled: Boolean = true,
    val requiredCapabilities: Set<CapabilityType> = setOf(CapabilityType.ACCESSIBILITY),
    val timestamp: Long = System.currentTimeMillis()
) {
    /**
     * Reconstructs a runnable ControlTask from this pending state.
     */
    fun toControlTask(): ControlTask {
        return ControlTask(
            taskId = taskId,
            domain = domain,
            application = AppTarget(name = appName, packageName = appPackage),
            operation = operation,
            intent = intent,
            parameters = parameters,
            rawCommand = originalCommand,
            requiresObservation = true,
            requiresVerification = true
        )
    }

    fun toJson(): String {
        val obj = JSONObject()
        obj.put("taskId", taskId)
        obj.put("originalCommand", originalCommand)
        obj.put("domain", domain)
        obj.put("appName", appName)
        obj.put("appPackage", appPackage)
        obj.put("operation", operation)
        obj.put("intent", intent)
        obj.put("currentStep", currentStep)
        obj.put("status", status.name)
        obj.put("resumeAfterAccessibilityEnabled", resumeAfterAccessibilityEnabled)
        obj.put("timestamp", timestamp)

        val paramsObj = JSONObject()
        for ((k, v) in parameters) {
            paramsObj.put(k, v)
        }
        obj.put("parameters", paramsObj)

        val capsArr = JSONArray()
        for (cap in requiredCapabilities) {
            capsArr.put(cap.name)
        }
        obj.put("requiredCapabilities", capsArr)

        return obj.toString()
    }

    companion object {
        fun fromControlTask(
            task: ControlTask,
            currentStep: Int = 0,
            status: TaskStatus = TaskStatus.WAITING_FOR_ACCESSIBILITY
        ): PendingTask {
            return PendingTask(
                taskId = task.taskId,
                originalCommand = task.rawCommand.ifBlank { "${task.application.name} ${task.operation}" },
                domain = task.domain,
                appName = task.application.name,
                appPackage = task.application.packageName,
                operation = task.operation,
                intent = task.intent,
                parameters = task.parameters,
                currentStep = currentStep,
                status = status,
                resumeAfterAccessibilityEnabled = true,
                requiredCapabilities = setOf(CapabilityType.ACCESSIBILITY)
            )
        }

        fun fromJson(jsonStr: String): PendingTask? {
            return try {
                val obj = JSONObject(jsonStr)
                val paramsMap = mutableMapOf<String, String>()
                val paramsObj = obj.optJSONObject("parameters")
                if (paramsObj != null) {
                    val keys = paramsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        paramsMap[k] = paramsObj.getString(k)
                    }
                }

                val capsSet = mutableSetOf<CapabilityType>()
                val capsArr = obj.optJSONArray("requiredCapabilities")
                if (capsArr != null) {
                    for (i in 0 until capsArr.length()) {
                        val name = capsArr.getString(i)
                        try {
                            capsSet.add(CapabilityType.valueOf(name))
                        } catch (_: Exception) {}
                    }
                }
                if (capsSet.isEmpty()) capsSet.add(CapabilityType.ACCESSIBILITY)

                PendingTask(
                    taskId = obj.getString("taskId"),
                    originalCommand = obj.optString("originalCommand", ""),
                    domain = obj.optString("domain", "application_control"),
                    appName = obj.optString("appName", "YouTube"),
                    appPackage = obj.optString("appPackage", "com.google.android.youtube"),
                    operation = obj.optString("operation", "search_and_play"),
                    intent = obj.optString("intent", "search_and_play"),
                    parameters = paramsMap,
                    currentStep = obj.optInt("currentStep", 0),
                    status = try {
                        TaskStatus.valueOf(obj.optString("status", TaskStatus.WAITING_FOR_ACCESSIBILITY.name))
                    } catch (_: Exception) {
                        TaskStatus.WAITING_FOR_ACCESSIBILITY
                    },
                    resumeAfterAccessibilityEnabled = obj.optBoolean("resumeAfterAccessibilityEnabled", true),
                    requiredCapabilities = capsSet,
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}
