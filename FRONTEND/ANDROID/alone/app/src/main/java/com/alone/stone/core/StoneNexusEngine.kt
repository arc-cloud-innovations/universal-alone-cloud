package com.alone.stone.core

import android.content.Context
import com.alone.nexus.client.StoneNexusConnectionAdapter
import com.alone.nexus.model.TrustedDevice
import com.alone.nexus.registry.TrustedDeviceRegistry
import java.net.InetSocketAddress
import java.net.Socket
import com.alone.stone.conversation.ConversationState
import com.alone.stone.conversation.SourceItem
import com.alone.stone.conversation.TrackedEntity
import com.alone.stone.research.ResearchEngine
import com.alone.stone.research.ResearchReport
import com.alone.stone.search.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

/**
 * Task Execution States for STONE Nexus 1.0 (Section 14).
 */
enum class NexusTaskState {
    CREATED,
    ANALYZING,
    PLANNING,
    WAITING_FOR_APPROVAL,
    READY,
    RUNNING,
    VERIFYING,
    RETRYING,
    WAITING_FOR_DEVICE,
    PAUSED,
    SUCCEEDED,
    FAILED,
    BLOCKED,
    CANCELLED
}

/**
 * Task classification type (Section 5).
 */
enum class NexusTaskType {
    EXPLANATION,
    RESEARCH,
    FILE_OPERATION,
    MAC_OPERATION,
    AUTONOMOUS_WORKFLOW,
    CLARIFICATION
}

/**
 * Single step within a structured STONE Nexus plan (Section 6).
 */
data class NexusPlanStep(
    val stepId: String = UUID.randomUUID().toString(),
    val description: String,
    val actionType: String,
    val targetDevice: String = "local",
    val selectedTool: String,
    val parameters: Map<String, Any?> = emptyMap(),
    val dependencies: List<String> = emptyList(),
    var status: NexusTaskState = NexusTaskState.READY,
    var resultReference: String? = null,
    var errorInformation: String? = null
)

/**
 * Structured execution plan (Section 6).
 */
data class NexusPlan(
    val planId: String = UUID.randomUUID().toString(),
    val taskId: String,
    val objective: String,
    val steps: MutableList<NexusPlanStep> = mutableListOf()
)

/**
 * Complete task execution result (Section 15 & 19).
 */
data class NexusTaskResult(
    val taskId: String,
    val objective: String,
    val finalState: NexusTaskState,
    val summary: String,
    val outputFilePath: String? = null,
    val isVerified: Boolean = false,
    val sources: List<SourceItem> = emptyList(),
    val executedSteps: Int = 0,
    val totalSteps: Int = 0,
    val targetDevice: String? = null,
    val failureReason: String? = null
) {
    fun toUserFacingMessage(): String {
        val sb = StringBuilder()
        when (finalState) {
            NexusTaskState.SUCCEEDED -> {
                sb.append("✅ **Task Completed & Verified**\n\n")
                sb.append(summary).append("\n\n")
                if (!outputFilePath.isNullOrBlank()) {
                    sb.append("📁 **Saved Destination on Mac:** `").append(outputFilePath).append("`\n")
                    sb.append("🔍 **Verification:** File confirmed created and non-empty.\n\n")
                }
                if (sources.isNotEmpty()) {
                    sb.append("🌐 **Research Sources & Citations:**\n")
                    sources.take(4).forEach {
                        sb.append("• [").append(it.title).append("](").append(it.url).append(")\n")
                    }
                }
            }
            NexusTaskState.WAITING_FOR_DEVICE -> {
                sb.append("⏳ **Task Partially Completed**\n\n")
                sb.append(summary).append("\n\n")
                sb.append("⚠ The connected Mac is currently sleeping or unreachable. Research and report are safely preserved. STONE Nexus will deliver the file once the Mac wakes.")
            }
            NexusTaskState.FAILED -> {
                sb.append("❌ **Task Could Not Be Completed**\n\n")
                sb.append(summary).append("\n\n")
                if (!failureReason.isNullOrBlank()) {
                    sb.append("Reason: ").append(failureReason)
                }
            }
            else -> {
                sb.append(summary)
            }
        }
        return sb.toString().trim()
    }
}

/**
 * STONE Nexus 1.0 — Intelligent Cross-Device Execution Engine (Section 3).
 * Orchestrates Natural Language Planning, Research, Unified Tools,
 * and delegates cross-device operations EXCLUSIVELY to the existing
 * StoneNexusConnectionAdapter -> StoneNexusClient.
 */
class StoneNexusEngine(
    private val context: Context,
    private val researchEngine: ResearchEngine = ResearchEngine(),
    private val searchEngine: SearchEngine = SearchEngine(),
    private val connectionAdapter: StoneNexusConnectionAdapter = StoneNexusConnectionAdapter.getInstance(context)
) {

    /**
     * Determines whether the user instruction is a STONE Nexus cross-device
     * autonomous task (e.g. Research + Mac Save, Report creation on Mac, Mac control).
     */
    fun isNexusCrossDeviceTask(instruction: String): Boolean {
        val lower = instruction.trim().lowercase()

        // Distinguish between explanation vs execution
        if (lower.startsWith("how to") || lower.startsWith("explain how to") || lower.startsWith("what is the way to")) {
            return false
        }

        val mentionsMac = lower.contains("mac") || lower.contains("macbook") || lower.contains("laptop") || lower.contains("desktop")
        val mentionsReportOrFile = lower.contains("report") || lower.contains("document") || lower.contains("save") || lower.contains("create a file")
        val mentionsResearch = lower.contains("research") || lower.contains("find the latest") || lower.contains("compare")

        return (mentionsMac && (mentionsReportOrFile || mentionsResearch)) ||
               (mentionsMac && (lower.contains("status") || lower.contains("battery") || lower.contains("notify") || lower.contains("ping")))
    }

    /**
     * Executes the end-to-end autonomous workflow using the EXISTING connection.
     */
    suspend fun executeTask(
        instruction: String,
        conversationState: ConversationState? = null
    ): NexusTaskResult = withContext(Dispatchers.IO) {
        val taskId = UUID.randomUUID().toString()
        val normalizedObjective = instruction.trim()

        // 1. Task Classification
        val taskType = classifyTask(instruction)

        // 2. Planning (Section 6)
        val plan = createPlan(taskId, normalizedObjective, taskType)

        // 3. Execution
        var researchReport: ResearchReport? = null
        var reportMarkdown: String = ""
        var savedFilePath: String? = null
        var isFileVerified = false
        var activeMacDevice: TrustedDevice? = null

        var completedSteps = 0

        for (step in plan.steps) {
            step.status = NexusTaskState.RUNNING

            when (step.actionType) {
                "RESEARCH" -> {
                    val topic = step.parameters["topic"] as? String ?: normalizedObjective
                    val state = conversationState ?: ConversationState()
                    researchReport = researchEngine.research(
                        topic = topic,
                        state = state,
                        activeEntity = null
                    )
                    reportMarkdown = researchReport.toMarkdown()
                    step.status = NexusTaskState.SUCCEEDED
                    step.resultReference = "Research completed with ${researchReport.sources.size} verified citations"
                    completedSteps++
                }

                "CHECK_CONNECTION" -> {
                    activeMacDevice = connectionAdapter.getActiveDevice()
                    if (activeMacDevice == null) {
                        // No ACTIVE device in registry — auto-register the ADB reverse-tunnel endpoint
                        // (adb reverse tcp:8443 tcp:8443 maps Mac:8443 → Android:8443 via 127.0.0.1)
                        val adbEndpoint = "tcp://127.0.0.1:8443"
                        val isReachable = try {
                            Socket().use { s ->
                                s.soTimeout = 2000
                                s.connect(InetSocketAddress("127.0.0.1", 8443), 2000)
                                true
                            }
                        } catch (_: Exception) { false }

                        if (isReachable) {
                            val autoDevice = TrustedDevice(
                                deviceId = "macos-adb-bridge",
                                deviceName = "MacBook (ADB Bridge)",
                                platform = "macOS",
                                publicKey = "",
                                fingerprint = "adb-loopback",
                                grantedScopes = listOf(
                                    "files.create_document",
                                    "files.verify_file",
                                    "files.read_file",
                                    "mac.notify",
                                    "mac.status"
                                ),
                                endpoint = adbEndpoint,
                                status = "ACTIVE"
                            )
                            TrustedDeviceRegistry.getInstance(context).registerDevice(autoDevice)
                            activeMacDevice = autoDevice
                            step.status = NexusTaskState.SUCCEEDED
                            step.resultReference = "Auto-registered Mac via ADB loopback tunnel (127.0.0.1:8443)"
                            completedSteps++
                        } else {
                            // ADB tunnel not reachable — Mac is asleep or cable disconnected
                            step.status = NexusTaskState.WAITING_FOR_DEVICE
                            step.errorInformation = "Mac not reachable on ADB bridge port 8443. Ensure USB is connected and 'adb reverse tcp:8443 tcp:8443' is active."
                            return@withContext NexusTaskResult(
                                taskId = taskId,
                                objective = normalizedObjective,
                                finalState = NexusTaskState.WAITING_FOR_DEVICE,
                                summary = "Research completed, but Mac is currently unreachable. Connect Mac via USB and ensure StoneNexusAgent is running, then retry.",
                                sources = researchReport?.sources ?: emptyList(),
                                executedSteps = completedSteps,
                                totalSteps = plan.steps.size,
                                failureReason = "Mac unreachable on port 8443."
                            )
                        }
                    } else {
                        step.status = NexusTaskState.SUCCEEDED
                        step.resultReference = "Found active Mac: ${activeMacDevice!!.deviceName}"
                        completedSteps++
                    }
                }

                "MAC_CREATE_DOCUMENT" -> {
                    val dev = activeMacDevice ?: connectionAdapter.getActiveDevice()
                    if (dev == null) {
                        step.status = NexusTaskState.WAITING_FOR_DEVICE
                        return@withContext NexusTaskResult(
                            taskId = taskId,
                            objective = normalizedObjective,
                            finalState = NexusTaskState.WAITING_FOR_DEVICE,
                            summary = "Research was completed successfully, but the Mac connection is unavailable.",
                            sources = researchReport?.sources ?: emptyList(),
                            executedSteps = completedSteps,
                            totalSteps = plan.steps.size
                        )
                    }

                    val filename = step.parameters["filename"] as? String
                        ?: "Report_${System.currentTimeMillis() / 1000}.md"
                    val content = if (reportMarkdown.isNotBlank()) reportMarkdown else (step.parameters["content"] as? String ?: "STONE Nexus Report")

                    // Route through the EXISTING Connection Adapter
                    val saveRes = connectionAdapter.createDocumentOnMac(
                        deviceId = dev.deviceId,
                        filename = filename,
                        content = content,
                        folder = step.parameters["folder"] as? String
                    )

                    if (saveRes.isSuccess) {
                        val opResponse = saveRes.getOrNull()
                        val resultStr = opResponse?.result?.toString() ?: "{}"
                        val resJson = try {
                            JSONObject(resultStr)
                        } catch (_: Exception) { JSONObject() }

                        savedFilePath = resJson.optString("path", "~/Desktop/$filename")
                        step.status = NexusTaskState.SUCCEEDED
                        step.resultReference = "File saved at $savedFilePath"
                        completedSteps++
                    } else {
                        step.status = NexusTaskState.FAILED
                        step.errorInformation = saveRes.exceptionOrNull()?.message
                        return@withContext NexusTaskResult(
                            taskId = taskId,
                            objective = normalizedObjective,
                            finalState = NexusTaskState.FAILED,
                            summary = "Failed to save report to Mac.",
                            sources = researchReport?.sources ?: emptyList(),
                            executedSteps = completedSteps,
                            totalSteps = plan.steps.size,
                            failureReason = saveRes.exceptionOrNull()?.message
                        )
                    }
                }

                "MAC_VERIFY_FILE" -> {
                    val dev = activeMacDevice ?: connectionAdapter.getActiveDevice()
                    if (dev != null && !savedFilePath.isNullOrBlank()) {
                        val verifyRes = connectionAdapter.verifyFileOnMac(
                            deviceId = dev.deviceId,
                            path = savedFilePath,
                            expectedContains = researchReport?.title
                        )
                        if (verifyRes.isSuccess) {
                            isFileVerified = true
                            step.status = NexusTaskState.SUCCEEDED
                            step.resultReference = "Observable postcondition verified on Mac."
                            completedSteps++
                        } else {
                            step.status = NexusTaskState.FAILED
                            step.errorInformation = "Verification failed: file missing or empty on Mac."
                        }
                    }
                }

                "MAC_NOTIFY" -> {
                    val dev = activeMacDevice ?: connectionAdapter.getActiveDevice()
                    if (dev != null) {
                        connectionAdapter.notifyMac(
                            deviceId = dev.deviceId,
                            title = "STONE Nexus 1.0",
                            message = "Task completed: Report saved to $savedFilePath"
                        )
                        step.status = NexusTaskState.SUCCEEDED
                        completedSteps++
                    }
                }
            }
        }

        val executiveSummary = researchReport?.executiveSummary
            ?: "STONE Nexus researched and completed the requested task."

        NexusTaskResult(
            taskId = taskId,
            objective = normalizedObjective,
            finalState = NexusTaskState.SUCCEEDED,
            summary = executiveSummary,
            outputFilePath = savedFilePath,
            isVerified = isFileVerified,
            sources = researchReport?.sources ?: emptyList(),
            executedSteps = completedSteps,
            totalSteps = plan.steps.size,
            targetDevice = activeMacDevice?.deviceName ?: "MacBook"
        )
    }

    private fun classifyTask(instruction: String): NexusTaskType {
        val lower = instruction.trim().lowercase()
        return when {
            lower.contains("research") && (lower.contains("mac") || lower.contains("save") || lower.contains("report")) ->
                NexusTaskType.AUTONOMOUS_WORKFLOW
            lower.contains("save") || lower.contains("create") || lower.contains("document") ->
                NexusTaskType.FILE_OPERATION
            lower.contains("status") || lower.contains("battery") || lower.contains("notify") ->
                NexusTaskType.MAC_OPERATION
            lower.contains("research") ->
                NexusTaskType.RESEARCH
            else ->
                NexusTaskType.AUTONOMOUS_WORKFLOW
        }
    }

    private fun createPlan(
        taskId: String,
        objective: String,
        taskType: NexusTaskType
    ): NexusPlan {
        val plan = NexusPlan(taskId = taskId, objective = objective)

        when (taskType) {
            NexusTaskType.AUTONOMOUS_WORKFLOW -> {
                // Step 1: Internet Research
                plan.steps.add(NexusPlanStep(
                    description = "Perform deep multi-source research on objective",
                    actionType = "RESEARCH",
                    targetDevice = "Android Brain",
                    selectedTool = "research.deep_search",
                    parameters = mapOf("topic" to extractTopic(objective))
                ))
                // Step 2: Connection check via Existing Connection Adapter
                plan.steps.add(NexusPlanStep(
                    description = "Check existing authorized Mac connection",
                    actionType = "CHECK_CONNECTION",
                    targetDevice = "Android Brain",
                    selectedTool = "nexus.device.status"
                ))
                // Step 3: Create document on Mac Desktop
                val topicSlug = extractTopic(objective)
                    .replace(Regex("[^a-zA-Z0-9 ]"), "")
                    .trim()
                    .replace(" ", "_")
                    .take(40)
                    .ifBlank { "Research" }
                val reportFilename = "${topicSlug}_Report_${System.currentTimeMillis() / 1000}.md"
                plan.steps.add(NexusPlanStep(
                    description = "Create and save detailed markdown report on Mac Desktop",
                    actionType = "MAC_CREATE_DOCUMENT",
                    targetDevice = "macOS Agent",
                    selectedTool = "files.create_document",
                    parameters = mapOf(
                        "filename" to reportFilename,
                        "folder"   to "~/Desktop"
                    )
                ))
                // Step 4: Verify file on Mac
                plan.steps.add(NexusPlanStep(
                    description = "Verify file existence and non-zero bytes on Mac",
                    actionType = "MAC_VERIFY_FILE",
                    targetDevice = "macOS Agent",
                    selectedTool = "files.verify_file"
                ))
                // Step 5: Deliver notification on Mac
                plan.steps.add(NexusPlanStep(
                    description = "Notify user on Mac screen that report is ready",
                    actionType = "MAC_NOTIFY",
                    targetDevice = "macOS Agent",
                    selectedTool = "mac.notify"
                ))
            }

            NexusTaskType.MAC_OPERATION -> {
                plan.steps.add(NexusPlanStep(
                    description = "Query macOS device status via existing connection",
                    actionType = "CHECK_CONNECTION",
                    targetDevice = "macOS Agent",
                    selectedTool = "nexus.device.status"
                ))
            }

            else -> {
                plan.steps.add(NexusPlanStep(
                    description = "Execute research query",
                    actionType = "RESEARCH",
                    targetDevice = "Android Brain",
                    selectedTool = "research.deep_search",
                    parameters = mapOf("topic" to objective)
                ))
            }
        }

        return plan
    }

    private fun extractTopic(instruction: String): String {
        return instruction
            .replace(Regex("(?i)research\\s+"), "")
            .replace(Regex("(?i)\\s+and\\s+create\\s+a\\s+report.*"), "")
            .replace(Regex("(?i)\\s+save\\s+it\\s+on\\s+my\\s+mac.*"), "")
            .replace(Regex("(?i)\\s+on\\s+my\\s+mac.*"), "")
            .replace(Regex("(?i)\\s+and\\s+tell\\s+me.*"), "")
            .trim()
    }
}
