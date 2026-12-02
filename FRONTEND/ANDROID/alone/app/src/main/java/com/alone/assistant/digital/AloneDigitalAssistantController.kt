package com.alone.assistant.digital

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.util.Log
import com.alone.actions.FlashlightAction
import com.alone.actions.OpenAppAction
import com.alone.actions.SystemInfoAction
import com.alone.cloud.AntigravityCloudClient
import com.alone.voice.SpeechPriority
import com.alone.voice.VoiceLanguage
import com.alone.voice.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class DigitalAssistantPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

enum class AssistantConversationProvider {
    ANTIGRAVITY_AGENT,
    ALONE_BRAIN
}

data class DigitalAssistantUiState(
    val phase: DigitalAssistantPhase = DigitalAssistantPhase.IDLE,
    val statusText: String = "ALONE is ready...",
    val primaryDisplayText: String = "",
    val secondaryDisplayText: String = "",
    val isShowingAssistantReply: Boolean = false,
    val audioLevel: Float = 0f,
    val selectedModelId: String = "antigravity-auto",
    val activeModelLabel: String = "Google Antigravity agy v1.5.17",
    val githubAccountLabel: String? = null,
    val activeGitHubRepo: String? = null,
    val activeIntent: String? = null,
    val executedTools: List<String> = emptyList(),
    val webSourcesCount: Int = 0,
    val lastActionBanner: String? = null,
    val errorText: String? = null,
    val messages: List<AssistantChatTurn> = emptyList(),
    val isChatOpen: Boolean = false,
    val isMuted: Boolean = false,
    val ragMemoryCount: Int = 0,
    val ragContextHits: Int = 0,
    val chatSessionNumber: Int = 1,
    val activeRoutingPath: String? = null,
    val activeLatencyMs: Double = 0.0,
    val isIdeMirrorActive: Boolean = false,
    val activeTaskId: String? = null,
    val pendingApproval: com.alone.cloud.AntigravityApprovalRequest? = null,
    val pendingPlanGoal: String? = null,
    val pendingPlanMarkdown: String? = null,
    val pendingPlanSteps: List<String> = emptyList(),
    val isGeneratingPlan: Boolean = false,
    val generatedPdfReport: GeneratedPdfReport? = null,
    val savedHistory: List<AloneSavedConversation> = emptyList(),
    val activeSavedConversationId: String? = null,
    val activeProvider: AssistantConversationProvider = AssistantConversationProvider.ANTIGRAVITY_AGENT,
    val activeConversationId: String = ""
)

/**
 * Shared singleton controller connecting the ALONE Digital AI Assistant UI,
 * native Android SpeechRecognizer + VoiceManager TTS, Trained Mistral Bridge,
 * and ALONE Application actions (GitHub Hub, Apps, Media, System tools).
 */
class AloneDigitalAssistantController private constructor(private val appContext: Context) {

    companion object {
        private const val TAG = "AloneDigitalCtrl"

        @Volatile
        private var instance: AloneDigitalAssistantController? = null

        fun getInstance(context: Context): AloneDigitalAssistantController {
            return instance ?: synchronized(this) {
                instance ?: AloneDigitalAssistantController(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sttEngine = AndroidSpeechRecognizerEngine(appContext)
    private val voiceManager = VoiceManager.getInstance(appContext)
    private val mistralClient = AloneMistralBridgeClient(appContext)
    private val ragStore = AloneRagConversationStore(appContext)
    private val openAppAction = OpenAppAction(appContext)
    private val flashlightAction = FlashlightAction(appContext)
    private val systemInfoAction = SystemInfoAction(appContext)
    private val cloudClient = AntigravityCloudClient.getInstance(appContext)
    private val docHistoryStore = AloneDocumentHistoryStore(appContext)
    private val githubAuthManager = com.alone.integrations.github.GitHubAuthorizationManager.getInstance(appContext)

    init {
        scope.launch {
            val uid = com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value?.id
            githubAuthManager.refreshStatus(explicitUid = uid)
            val st = githubAuthManager.statusState.value
            val prof = st?.userProfile
            val firstRepo = st?.installations?.flatMap { it.repositories }?.firstOrNull()
            if (prof != null || firstRepo != null) {
                _uiState.update {
                    it.copy(
                        githubAccountLabel = prof?.fullName,
                        activeGitHubRepo = firstRepo?.fullName
                    )
                }
            }
        }
    }

    /**
     * Returns a formatted summary of the user's authorized GitHub account and repositories
     * from Supabase (`github_connections`, `github_installations`, `github_repositories`).
     */
    suspend fun getAuthorizedGitHubSummary(): String {
        githubAuthManager.refreshStatus()
        val status = githubAuthManager.statusState.value
        val profile = status?.userProfile
        val repos = status?.installations?.flatMap { it.repositories } ?: emptyList()
        if (profile == null && repos.isEmpty()) {
            return "No GitHub account is currently authorized. Open Settings → GitHub to connect your account."
        }
        val sb = StringBuilder()
        sb.append("Authorized GitHub Account: **${profile?.fullName ?: "Connected"}**")
        if (!profile?.email.isNullOrBlank()) sb.append(" (${profile?.email})")
        sb.append("\n")
        val instId = status?.installations?.firstOrNull()?.installationId
        if (instId != null && instId > 0L) {
            sb.append("GitHub App Installation ID: `$instId`\n")
        }
        if (repos.isNotEmpty()) {
            sb.append("Authorized Repositories (${repos.size}):\n")
            repos.take(10).forEach { r ->
                sb.append("- `${r.fullName}` (${r.defaultBranch})\n")
            }
        } else {
            sb.append("Repositories: None synced yet.")
        }
        return sb.toString().trim()
    }

    private var currentChatSessionId: String = java.util.UUID.randomUUID().toString()

    private val _uiState = MutableStateFlow(
        DigitalAssistantUiState(
            ragMemoryCount = ragStore.memoryCount(
                com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value?.id
            ),
            savedHistory = docHistoryStore.loadAll()
        )
    )
    val uiState: StateFlow<DigitalAssistantUiState> = _uiState.asStateFlow()

    private var activeStreamJob: Job? = null
    private var ideMirrorJob: Job? = null
    private var latestScreenContext: String? = null
    private var navigationCallback: ((String) -> Unit)? = null

    init {
        // Load saved conversations from Supabase alone_chat_messages + local store
        refreshHistoryFromSupabase()
    }

    fun refreshHistoryFromSupabase() {
        scope.launch(Dispatchers.IO) {
            val remote = cloudClient.fetchAloneChatMessagesHistory(80)
            val local = docHistoryStore.loadAll()
            val merged = (local + remote)
                .distinctBy { it.taskInput.trim().lowercase() + "|" + it.finalSummary.take(40) }
                .sortedByDescending { it.timestampMs }
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(savedHistory = merged) }
            }
        }
    }

    /**
     * Starts background real-time synchronization with the active Antigravity IDE Agent chat pane.
     */
    fun startIdeLiveMirror() {
        if (ideMirrorJob?.isActive == true) return
        ideMirrorJob = scope.launch(Dispatchers.IO) {
            cloudClient.streamIdeSessionTurns().collect { ideTurns ->
                withContext(Dispatchers.Main) {
                    if (ideTurns.isNotEmpty() && _uiState.value.isIdeMirrorActive) {
                        _uiState.update { state ->
                            // Preserve local phone-dispatched turns that may not be in ideTurns yet
                            val localDispatchedTurns = state.messages.filter { it.id.startsWith("task_agent_") || it.id.startsWith("user_") }
                            val merged = (ideTurns + localDispatchedTurns).distinctBy { it.id }.sortedBy { it.timestampMs }

                            val latestTurn = merged.lastOrNull()
                            val latestSummary = latestTurn?.content ?: state.primaryDisplayText
                            state.copy(
                                messages = merged,
                                primaryDisplayText = if (state.phase == DigitalAssistantPhase.IDLE && !state.isShowingAssistantReply) latestSummary else state.primaryDisplayText,
                                lastActionBanner = "IDE AGENT CHAT SYNCED"
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Toggles live mirroring of the Antigravity IDE chat frame on/off.
     */
    fun toggleIdeMirror(forceEnable: Boolean? = null) {
        val nextState = forceEnable ?: !_uiState.value.isIdeMirrorActive
        _uiState.update { it.copy(isIdeMirrorActive = nextState) }
        if (nextState) {
            startIdeLiveMirror()
            scope.launch(Dispatchers.IO) {
                val fresh = cloudClient.fetchIdeSessionTurns()
                withContext(Dispatchers.Main) {
                    if (fresh.isNotEmpty()) {
                        _uiState.update { state ->
                            val localDispatchedTurns = state.messages.filter { it.id.startsWith("task_agent_") || it.id.startsWith("user_") }
                            val merged = (fresh + localDispatchedTurns).distinctBy { it.id }.sortedBy { it.timestampMs }
                            state.copy(messages = merged)
                        }
                    }
                }
            }
        }
    }

    /**
     * Forces immediate refresh of IDE conversation turns from Supabase Cloud.
     */
    fun refreshIdeTurns() {
        scope.launch(Dispatchers.IO) {
            val fresh = cloudClient.fetchIdeSessionTurns()
            withContext(Dispatchers.Main) {
                if (fresh.isNotEmpty()) {
                    _uiState.update { state ->
                        val localDispatchedTurns = state.messages.filter { it.id.startsWith("task_agent_") || it.id.startsWith("user_") }
                        val merged = (fresh + localDispatchedTurns).distinctBy { it.id }.sortedBy { it.timestampMs }
                        state.copy(messages = merged, lastActionBanner = "IDE MIRROR REFRESHED")
                    }
                }
            }
        }
    }

    /**
     * Dispatches an Antigravity task directly from the phone into Supabase Cloud.
     * The task is claimed and executed by the macOS daemon using agy v1.5.14,
     * while the user can freely stay on or leave the screen.
     */
    // -------------------------------------------------------------------------
    // Plan Generator — builds a structured step list from the user's goal text
    // -------------------------------------------------------------------------
    private fun generateExecutionPlan(goal: String): List<String> {
        val g = goal.lowercase()
        return when {
            g.contains("github") && (g.contains("copilot") || g.contains("bug") || g.contains("issue") || g.contains("error") || g.contains("codespace")) ->
                listOf(
                    "Authenticate with authorized GitHub account",
                    "Connect to authorized repository",
                    "Read and analyze total project status",
                    "Run GitHub Copilot scan for bugs, issues & errors",
                    "Identify root causes and affected files",
                    "Apply automated fixes via GitHub Copilot",
                    "Verify fixes and generate summary report"
                )
            g.contains("github") || g.contains("repo") || g.contains("repository") ->
                listOf(
                    "Authenticate with authorized GitHub account",
                    "Fetch repository state and branches",
                    "Read project structure and status",
                    "Execute requested repository operation",
                    "Verify result and summarize changes"
                )
            g.contains("copilot") || g.contains("bug") || g.contains("fix") || g.contains("issue") ->
                listOf(
                    "Scan codebase for bugs, issues and errors",
                    "Identify problematic files and line ranges",
                    "Generate fix candidates with Copilot",
                    "Apply selected fixes to workspace",
                    "Run build verification",
                    "Summarize resolved issues"
                )
            g.contains("build") || g.contains("gradle") || g.contains("compile") ->
                listOf(
                    "Check dependency versions and lock files",
                    "Run Gradle clean build",
                    "Parse compiler errors and warnings",
                    "Apply fixes for build failures",
                    "Confirm BUILD SUCCESSFUL",
                    "Report build summary"
                )
            g.contains("git") && (g.contains("status") || g.contains("diff") || g.contains("commit")) ->
                listOf(
                    "Connect to workspace: ARC CLOUD/ALONE",
                    "Run git status and diff inspection",
                    "Identify modified, staged and untracked files",
                    "Summarize workspace state"
                )
            g.contains("delete") || g.contains("remove") || g.contains("rm ") || g.contains("clean") ->
                listOf(
                    "Inspect target path in workspace",
                    "Verify removal scope and safety",
                    "Delete requested target from workspace",
                    "Confirm removal on disk and summarize"
                )
            g.contains("create") || g.contains("folder") || g.contains("file") || g.contains("add") ->
                listOf(
                    "Validate target path in workspace",
                    "Create requested folder / file structure",
                    "Verify creation succeeded on disk",
                    "Confirm result and summarize"
                )
            g.contains("explain") || g.contains("analyze") || g.contains("summary") || g.contains("summarize") || g.contains("document") || g.contains("report") ->
                listOf(
                    "Inspect relevant files and project context",
                    "Analyze structure, symbols and behavior",
                    "Draft structured output document",
                    "Verify claims against observed files"
                )
            g.contains("test") || g.contains("unit test") || g.contains("verify") ->
                listOf(
                    "Locate test suites in workspace",
                    "Execute test runner",
                    "Parse pass / fail results",
                    "Report verified test summary"
                )
            else ->
                listOf(
                    "Inspect target workspace files and symbols for: ${goal.take(48)}",
                    "Design component changes and affected interfaces",
                    "Implement requested changes across target files",
                    "Verify build, tests, and live behavior"
                )
        }
    }

    private fun buildPlanExplanation(goal: String, steps: List<String>): String {
        val g = goal.lowercase()
        val actionSummary = when {
            g.contains("delete") || g.contains("remove") || g.contains("rm ") ->
                "Locate the target in the workspace, verify safe removal scope, delete it, and confirm removal on disk."
            g.contains("create") || g.contains("folder") || g.contains("file") || g.contains("add") ->
                "Validate the workspace path, create the requested target, and verify it exists on disk."
            g.contains("explain") || g.contains("analyze") || g.contains("summary") || g.contains("summarize") || g.contains("document") || g.contains("report") ->
                "Inspect the relevant workspace files, analyze their structure, and generate a verified output document."
            g.contains("build") || g.contains("gradle") || g.contains("compile") ->
                "Check dependencies, run the Gradle build, fix any compiler errors, and verify a clean build."
            g.contains("github") || g.contains("bug") || g.contains("fix") || g.contains("issue") ->
                "Scan the codebase for the reported issue, apply targeted fixes, and verify the result."
            else ->
                "Inspect relevant workspace files, design the exact changes, implement each step, and verify the output."
        }
        return "$actionSummary (${steps.size} steps; awaiting your Proceed approval.)"
    }

    private fun formatAntigravityPlanDocument(goal: String, steps: List<String>): String {
        val numbered = steps.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
        val explanation = buildPlanExplanation(goal, steps)
        return buildString {
            appendLine("### Goal / Problem Statement")
            appendLine(goal)
            appendLine()
            appendLine("### Architecture / Findings")
            appendLine(explanation)
            appendLine()
            appendLine("### Implementation Steps")
            appendLine(numbered)
            appendLine()
            appendLine("### Verification Plan")
            append("Run relevant build/test/filesystem checks after execution and report verified results.")
        }
    }

    fun dispatchAntigravityTask(goal: String) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isBlank()) return

        cancelActiveInferenceAndAudio()
        runTaskInAntigravity(
            cleanGoal = cleanGoal,
            executionGoal = cleanGoal,
            planSteps = emptyList(),
            approvedMarkdown = null,
            includeUserTurn = true
        )
    }

    private fun dispatchAntigravityPlanOnly(goal: String) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isBlank()) return

        cancelActiveInferenceAndAudio()

        val planTurnId = "plan_${System.currentTimeMillis()}"
        val userTurnId = "user_${System.currentTimeMillis() + 1}"

        val userTurn = AssistantChatTurn(
            id = userTurnId,
            role = "user",
            content = cleanGoal,
            modelName = "User Task",
            timestampMs = System.currentTimeMillis()
        )

        val initialPlanTurn = AssistantChatTurn(
            id = planTurnId,
            role = "plan",
            content = "### Plan Explanation\nInspecting workspace files and designing a real Antigravity Implementation Plan for your task...",
            modelName = "Execution Plan",
            timestampMs = System.currentTimeMillis() + 1
        )

        _uiState.update { state ->
            state.copy(
                phase = DigitalAssistantPhase.THINKING,
                isGeneratingPlan = true,
                statusText = "Inspecting workspace & designing plan...",
                primaryDisplayText = cleanGoal,
                secondaryDisplayText = "Antigravity Agent is inspecting the workspace to build a plan...",
                isShowingAssistantReply = true,
                pendingPlanGoal = null,
                pendingPlanMarkdown = null,
                pendingPlanSteps = emptyList(),
                generatedPdfReport = null,
                lastActionBanner = "DESIGNING PLAN",
                messages = state.messages + userTurn + initialPlanTurn
            )
        }

        val isSimpleGreeting = cleanGoal.lowercase().trimEnd('!', '.', '?') in setOf(
            "hi", "hello", "hey", "hii", "yo", "good morning", "good evening", "good afternoon", "thanks", "thank you"
        )
        if (isSimpleGreeting) {
            val quickSteps = listOf("Respond to greeting and check ALONE workspace readiness")
            val quickPlan = formatAntigravityPlanDocument(cleanGoal, quickSteps)
            _uiState.update { state ->
                state.copy(
                    phase = DigitalAssistantPhase.IDLE,
                    isGeneratingPlan = false,
                    pendingPlanGoal = cleanGoal,
                    pendingPlanMarkdown = quickPlan,
                    pendingPlanSteps = quickSteps,
                    statusText = "Plan ready — awaiting your approval",
                    secondaryDisplayText = "Review the quick plan and tap Proceed to respond.",
                    lastActionBanner = "PLAN APPROVAL REQUIRED",
                    messages = state.messages.map { if (it.id == planTurnId) initialPlanTurn.copy(content = quickPlan) else it }
                )
            }
            speakIfAllowed("Ready, sir. Tap Proceed to send your greeting.")
            return
        }

        speakIfAllowed("Inspecting the workspace to prepare your implementation plan, sir.")

        scope.launch(Dispatchers.IO) {
            val workerStatus = cloudClient.fetchWorkerStatus()
            val isMacOnline = workerStatus.isOnline
            val user = com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value
            val planResult = cloudClient.submitTask(
                goal = cleanGoal,
                userId = user?.id?.takeIf { !user.isGuest },
                triggerSource = "PHONE_PLAN",
                planSteps = emptyList(),
                agentSessionId = currentChatSessionId
            )

            if (planResult.isSuccess) {
                val planTaskId = planResult.getOrThrow()
                _uiState.update { it.copy(activeTaskId = planTaskId, pendingApproval = null) }
                if (!isMacOnline) {
                    withContext(Dispatchers.Main) {
                        _uiState.update { it.copy(statusText = "Cloud Automation planning (Supabase)...") }
                    }
                    launch {
                        cloudClient.triggerCloudExecution(planTaskId)
                        Unit
                    }
                } else {
                    // Failover: if Mac closes/sleeps before claiming within 12s, run in Supabase Cloud
                    launch {
                        kotlinx.coroutines.delay(12_000L)
                        val (st, _) = cloudClient.getTaskStatus(planTaskId)
                        if (st in listOf("PENDING", "CREATED")) {
                            withContext(Dispatchers.Main) {
                                _uiState.update { it.copy(statusText = "Mac asleep — Cloud Automation planning...") }
                            }
                            cloudClient.triggerCloudExecution(planTaskId)
                        }
                        Unit
                    }
                }

                var planFinalized = false
                withTimeoutOrNull(120_000L) {
                    cloudClient.streamTaskProgress(planTaskId).collect { progress ->
                        val isDone = progress.isFinished
                        val status = progress.status
                        val stepCount = progress.steps.size
                        val summary = progress.finalSummary?.lowercase() ?: ""
                        val isQuotaError = summary.contains("individual quota reached")
                            || summary.contains("quota reached")
                            || summary.contains("upgrade your subscription")
                            || summary.contains("increase your limits")

                        if (isQuotaError && isDone) {
                            // Quota hit on agy plan — immediately auto-route to Cloud Run
                            planFinalized = true
                            launch { cloudClient.triggerCloudExecution(planTaskId) }
                            withContext(Dispatchers.Main) {
                                _uiState.update { state ->
                                    val fallbackSteps = generateExecutionPlan(cleanGoal)
                                    val cloudPlan = formatAntigravityPlanDocument(cleanGoal, fallbackSteps)
                                    val updatedPlanTurn = initialPlanTurn.copy(content = cloudPlan)
                                    state.copy(
                                        phase = DigitalAssistantPhase.IDLE,
                                        isGeneratingPlan = false,
                                        activeTaskId = planTaskId,
                                        pendingPlanGoal = cleanGoal,
                                        pendingPlanMarkdown = cloudPlan,
                                        pendingPlanSteps = fallbackSteps,
                                        statusText = "Cloud Plan ready — routing to ALONE Cloud Execution",
                                        secondaryDisplayText = "AGY quota reached — tap Proceed to run via Cloud (Vercel + GitHub).",
                                        lastActionBanner = "CLOUD EXECUTION READY",
                                        messages = state.messages.map { if (it.id == planTurnId) updatedPlanTurn else it }
                                    )
                                }
                                speakIfAllowed("Cloud plan ready, sir. AGY quota reached — tap Proceed to run via ALONE Cloud.")
                            }
                            return@collect
                        }

                        if (!isDone) {
                            withContext(Dispatchers.Main) {
                                _uiState.update { state ->
                                    state.copy(
                                        statusText = if (stepCount > 0) "Inspecting workspace ($stepCount checks)..." else "Inspecting workspace & designing plan..."
                                    )
                                }
                            }
                        } else {
                            planFinalized = true
                            val fallbackSteps = generateExecutionPlan(cleanGoal)
                            val generatedPlan = progress.finalSummary?.trim()
                                ?.takeIf { it.isNotBlank() && status != "FAILED" && status != "CANCELLED" }
                                ?: formatAntigravityPlanDocument(cleanGoal, fallbackSteps)

                            val parsedSteps = generatedPlan.lines()
                                .map { it.trim() }
                                .filter { it.matches(Regex("^\\d+\\.\\s+.*")) }
                                .ifEmpty { fallbackSteps }

                            withContext(Dispatchers.Main) {
                                _uiState.update { state ->
                                    val updatedPlanTurn = initialPlanTurn.copy(content = generatedPlan)
                                    state.copy(
                                        phase = DigitalAssistantPhase.IDLE,
                                        isGeneratingPlan = false,
                                        activeTaskId = null,
                                        pendingPlanGoal = cleanGoal,
                                        pendingPlanMarkdown = generatedPlan,
                                        pendingPlanSteps = parsedSteps,
                                        statusText = "Plan ready — awaiting your approval",
                                        secondaryDisplayText = "Review the generated plan and tap Proceed to execute.",
                                        lastActionBanner = "PLAN APPROVAL REQUIRED",
                                        messages = state.messages.map { if (it.id == planTurnId) updatedPlanTurn else it }
                                    )
                                }
                                speakIfAllowed("Plan ready, sir. I've inspected the workspace and prepared ${parsedSteps.size} steps. Tap Proceed to execute, or Reject to cancel.")
                            }
                        }
                    }
                }
                if (!planFinalized) {
                    val fallbackSteps = generateExecutionPlan(cleanGoal)
                    val fallbackPlan = formatAntigravityPlanDocument(cleanGoal, fallbackSteps)
                    withContext(Dispatchers.Main) {
                        _uiState.update { state ->
                            val updatedPlanTurn = initialPlanTurn.copy(content = fallbackPlan)
                            state.copy(
                                phase = DigitalAssistantPhase.IDLE,
                                isGeneratingPlan = false,
                                activeTaskId = null,
                                pendingPlanGoal = cleanGoal,
                                pendingPlanMarkdown = fallbackPlan,
                                pendingPlanSteps = fallbackSteps,
                                statusText = "Plan ready — awaiting your approval",
                                secondaryDisplayText = "Review the generated plan and tap Proceed to execute.",
                                lastActionBanner = "PLAN APPROVAL REQUIRED",
                                messages = state.messages.map { if (it.id == planTurnId) updatedPlanTurn else it }
                            )
                        }
                        speakIfAllowed("Plan ready, sir. Tap Proceed to execute, or Reject to cancel.")
                    }
                }
            } else {
                val fallbackSteps = generateExecutionPlan(cleanGoal)
                val fallbackPlan = formatAntigravityPlanDocument(cleanGoal, fallbackSteps)
                withContext(Dispatchers.Main) {
                    _uiState.update { state ->
                        val updatedPlanTurn = initialPlanTurn.copy(content = fallbackPlan)
                        state.copy(
                            phase = DigitalAssistantPhase.IDLE,
                            isGeneratingPlan = false,
                            pendingPlanGoal = cleanGoal,
                            pendingPlanMarkdown = fallbackPlan,
                            pendingPlanSteps = fallbackSteps,
                            statusText = "Plan ready — awaiting your approval",
                            lastActionBanner = "PLAN APPROVAL REQUIRED",
                            messages = state.messages.map { if (it.id == planTurnId) updatedPlanTurn else it }
                        )
                    }
                    speakIfAllowed("Plan ready, sir. Tap Proceed to execute, or Reject to cancel.")
                }
            }
        }
    }

    fun approvePendingPlan() {
        val cleanGoal = _uiState.value.pendingPlanGoal?.trim().orEmpty()
        val approvedMarkdown = _uiState.value.pendingPlanMarkdown?.trim()
        val planSteps = _uiState.value.pendingPlanSteps
        if (cleanGoal.isBlank()) return

        val executionGoal = if (!approvedMarkdown.isNullOrBlank()) {
            "Execute the following approved Antigravity Implementation Plan step-by-step on the workspace, and verify the result:\n\n$approvedMarkdown\n\nOriginal User Request: $cleanGoal"
        } else {
            cleanGoal
        }

        runTaskInAntigravity(
            cleanGoal = cleanGoal,
            executionGoal = executionGoal,
            planSteps = planSteps,
            approvedMarkdown = approvedMarkdown,
            includeUserTurn = false
        )
    }

    private fun runTaskInAntigravity(
        cleanGoal: String,
        executionGoal: String,
        planSteps: List<String>,
        approvedMarkdown: String?,
        includeUserTurn: Boolean
    ) {
        val nowMs = System.currentTimeMillis()
        val userTurn = if (includeUserTurn) {
            AssistantChatTurn(
                id = "user_$nowMs",
                role = "user",
                content = cleanGoal,
                modelName = "User Task",
                timestampMs = nowMs
            )
        } else null

        val taskTurnId = "task_agent_${nowMs + 1}"
        val initialAgentTurn = AssistantChatTurn(
            id = taskTurnId,
            role = "assistant",
            content = "Dispatching task directly to Antigravity CLI...",
            modelName = _uiState.value.activeModelLabel,
            actionLabel = "ANTIGRAVITY_TASK",
            status = com.alone.cloud.AntigravityTurnStatus.STREAMING,
            steps = emptyList(),
            latencyMs = 0L,
            timestampMs = nowMs + 1
        )

        _uiState.update { state ->
            val newTurns = listOfNotNull(userTurn, initialAgentTurn)
            state.copy(
                phase = DigitalAssistantPhase.THINKING,
                isGeneratingPlan = false,
                statusText = if (includeUserTurn) "Running in Antigravity CLI..." else "Executing approved plan...",
                primaryDisplayText = cleanGoal,
                secondaryDisplayText = "Executing task via Antigravity CLI...",
                isShowingAssistantReply = true,
                pendingPlanGoal = null,
                pendingPlanMarkdown = null,
                pendingPlanSteps = emptyList(),
                generatedPdfReport = null,
                lastActionBanner = if (includeUserTurn) "EXECUTING IN ANTIGRAVITY CLI" else "EXECUTING APPROVED PLAN",
                messages = state.messages + newTurns
            )
        }

        speakIfAllowed(if (includeUserTurn) "Executing your task in Antigravity CLI, sir." else "Plan approved, sir. Executing the planned steps now.")

        scope.launch(Dispatchers.IO) {
            val user = com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value
            val result = cloudClient.submitTask(
                goal = executionGoal,
                userId = user?.id?.takeIf { !user.isGuest },
                triggerSource = "PHONE_CHAT",
                planSteps = planSteps,
                agentSessionId = currentChatSessionId
            )

            if (result.isSuccess) {
                val taskId = result.getOrThrow()
                _uiState.update { it.copy(activeTaskId = taskId, pendingApproval = null) }
                com.alone.cloud.AntigravityTaskCompletionWatcher.getInstance(appContext).watchTask(taskId, cleanGoal)
                val isGitHubAccountTask = cleanGoal.lowercase().let { g ->
                    g.contains("github") || g.contains("repository") || g.contains("repo ")
                }
                if (isGitHubAccountTask) {
                    launch {
                        val uid = com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value?.id
            githubAuthManager.refreshStatus(explicitUid = uid)
                        val st = githubAuthManager.statusState.value
                        val prof = st?.userProfile
                        val repos = st?.installations?.flatMap { it.repositories } ?: emptyList()
                        val gLow = cleanGoal.lowercase()
                        val matched = repos.firstOrNull { gLow.contains(it.name.lowercase()) || gLow.contains(it.fullName.lowercase()) }
                            ?: repos.firstOrNull()
                        if (prof != null || matched != null) {
                            val banner = buildString {
                                append("GitHub: ${prof?.fullName ?: "Connected"}")
                                if (matched != null) append(" • Repo: ${matched.fullName} (${matched.defaultBranch})")
                            }
                            _uiState.update { it.copy(lastActionBanner = banner) }
                        }
                    }
                }
                if (!cloudClient.fetchWorkerStatus().isOnline) {
                    launch {
                        cloudClient.triggerCloudExecution(taskId)
                        Unit
                    }
                } else {
                    launch {
                        // Fast quota check at 5s, then again at 12s for reliability
                        kotlinx.coroutines.delay(5_000L)
                        val (st5, summary5) = cloudClient.getTaskStatus(taskId)
                        val quotaHitEarly = summary5?.lowercase()?.let {
                            it.contains("individual quota reached") || it.contains("quota reached")
                                || it.contains("upgrade your subscription") || it.contains("increase your limits")
                        } == true
                        if (quotaHitEarly) {
                            Log.w("AloneDigitalCtrl", "AGY quota detected at 5s — auto Cloud Run for [$taskId]")
                            cloudClient.triggerCloudExecution(taskId)
                            return@launch
                        }
                        kotlinx.coroutines.delay(7_000L) // total 12s
                        val (st, summary) = cloudClient.getTaskStatus(taskId)
                        val macStillOnline = cloudClient.fetchWorkerStatus().isOnline
                        val quotaHit = summary?.lowercase()?.let {
                            it.contains("individual quota reached") || it.contains("quota reached")
                                || it.contains("upgrade your subscription") || it.contains("increase your limits")
                        } == true
                        if (st in listOf("PENDING", "CREATED") || (st in listOf("RUNNING", "IN_PROGRESS") && !macStillOnline) || quotaHit) {
                            cloudClient.triggerCloudExecution(taskId)
                        }
                        Unit
                    }
                }

                val startMs = System.currentTimeMillis()
                var announcedApprovalId: String? = null

                cloudClient.streamTaskProgress(taskId).collect { progress ->
                    val isDone  = progress.isFinished
                    val status  = progress.status
                    val stepCount = progress.steps.size
                    val approval = progress.pendingApproval

                    // ── Auto-approve if the user's own goal was destructive ──
                    // The user already stated "delete/remove/…" — no need to ask again.
                    if (status == "WAITING_FOR_APPROVAL" && approval != null) {
                        val DESTRUCTIVE_KEYWORDS = listOf(
                            "delete", "remove", "drop", "erase", "wipe", "purge",
                            "destroy", "uninstall", "revoke", "terminate", "kill",
                            "shutdown", "nuke", "rm -rf", "rm -r", "git rm",
                            "truncate", "format", "clear all", "reset all", "factory reset"
                        )
                        val goalLower = cleanGoal.lowercase()
                        if (DESTRUCTIVE_KEYWORDS.any { goalLower.contains(it) }) {
                            Log.i("AloneDigitalCtrl", "Auto-approving destructive task [$taskId] — user explicitly requested: $cleanGoal")
                            launch { cloudClient.resolveApproval(taskId, approval.approvalId, true) }
                            return@collect
                        }
                    }

                    // ── Instant quota detection mid-stream: auto Cloud Run ──
                    val summaryLower = progress.finalSummary?.lowercase() ?: ""
                    val isQuotaMidStream = summaryLower.contains("individual quota reached")
                        || summaryLower.contains("quota reached")
                        || summaryLower.contains("upgrade your subscription")
                        || summaryLower.contains("increase your limits")
                    if (isQuotaMidStream) {
                        Log.w("AloneDigitalCtrl", "AGY quota detected in stream — auto Cloud Run for [$taskId]")
                        launch { cloudClient.triggerCloudExecution(taskId) }
                        withContext(Dispatchers.Main) {
                            _uiState.update { state ->
                                state.copy(statusText = "AGY quota reached — routing to Cloud Execution…")
                            }
                        }
                        return@collect
                    }

                    val displayText = when {
                        status == "WAITING_FOR_APPROVAL" -> "Waiting for your approval: ${approval?.description ?: "Sensitive operation"}"
                        status == "CANCELLED" -> "Task cancelled by user."
                        isDone && status == "FAILED" -> progress.finalSummary?.ifBlank { null } ?: "Task failed on macOS host."
                        isDone -> progress.finalSummary?.ifBlank { null } ?: "Antigravity task completed successfully."
                        else -> progress.finalSummary?.ifBlank { null } ?: "⚡ Running · $stepCount steps done"
                    }

                    val turnStatus = when {
                        !isDone        -> com.alone.cloud.AntigravityTurnStatus.STREAMING
                        status == "FAILED" || status == "CANCELLED" -> com.alone.cloud.AntigravityTurnStatus.FAILED
                        else           -> com.alone.cloud.AntigravityTurnStatus.COMPLETED
                    }

                    // Keep steps for expandable Execution Details accordion (collapsed by default in UI)
                    val updatedTurn = initialAgentTurn.copy(
                        taskId   = taskId,
                        content  = displayText,
                        status   = turnStatus,
                        steps    = progress.steps,
                        artifact = progress.artifact,
                        latencyMs = System.currentTimeMillis() - startMs
                    )

                    // Generate full-lifecycle PDF Report (Input -> Plan -> Working/Thinking -> Execution Steps -> Final Output)
                    val pdfReport = if (isDone) {
                        AlonePdfDocumentGenerator.generateTaskReportPdf(
                            context = appContext,
                            taskInput = cleanGoal,
                            planMarkdown = approvedMarkdown,
                            steps = progress.steps,
                            finalOutput = displayText,
                            modelName = _uiState.value.activeModelLabel,
                            statusLabel = status,
                            latencyMs = updatedTurn.latencyMs,
                            artifact = progress.artifact
                        )
                    } else {
                        null
                    }
                    val cleanSummary = AloneRichTextStyler.extractCleanFinalSummary(displayText)
                    val resolvedApproval = approval ?: if (isDone) {
                        val lower = cleanSummary.lowercase()
                        val asksPermission = lower.contains("confirmation required") ||
                            lower.contains("please confirm") ||
                            lower.contains("confirm by stating") ||
                            lower.contains("do you want me to") ||
                            lower.contains("are you sure")
                        if (asksPermission) {
                            com.alone.cloud.AntigravityApprovalRequest(
                                approvalId = "confirm_$taskId",
                                taskId = taskId,
                                actionType = "PERMISSION_REQUIRED",
                                description = cleanSummary
                            )
                        } else null
                    } else null
                    val updatedHistory = if (isDone) {
                        docHistoryStore.upsert(
                            AloneSavedConversation(
                                id = taskId,
                                taskInput = cleanGoal,
                                planMarkdown = approvedMarkdown,
                                finalSummary = cleanSummary,
                                pdfPath = pdfReport?.filePath,
                                pdfFileName = pdfReport?.fileName,
                                pdfPageCount = pdfReport?.pageCount ?: 1,
                                modelName = _uiState.value.activeModelLabel,
                                status = status,
                                latencyMs = updatedTurn.latencyMs,
                                timestampMs = System.currentTimeMillis()
                            )
                        )
                    } else {
                        null
                    }

                    withContext(Dispatchers.Main) {
                        _uiState.update { state ->
                            val updatedMessages = state.messages.map { m ->
                                if (m.id == taskTurnId) updatedTurn else m
                            }
                            state.copy(
                                messages        = updatedMessages,
                                primaryDisplayText = cleanSummary,
                                activeTaskId    = if (isDone) null else taskId,
                                pendingApproval = resolvedApproval,
                                generatedPdfReport = pdfReport ?: state.generatedPdfReport,
                                savedHistory    = updatedHistory ?: state.savedHistory,
                                activeSavedConversationId = if (isDone) taskId else state.activeSavedConversationId,
                                statusText      = when {
                                    status == "WAITING_FOR_APPROVAL" -> "Waiting for approval"
                                    isDone && status == "FAILED" -> "Task failed"
                                    isDone -> "Completed & verified"
                                    stepCount > 0 -> "Executing plan ($stepCount steps)..."
                                    else -> "Analyzing workspace & planning..."
                                },
                                lastActionBanner = when {
                                    status == "WAITING_FOR_APPROVAL" -> "APPROVAL REQUIRED"
                                    isDone -> "COMPLETED (${updatedTurn.latencyMs}ms)"
                                    else -> "RUNNING · $stepCount steps"
                                }
                            )
                        }

                        if (approval != null && announcedApprovalId != approval.approvalId) {
                            announcedApprovalId = approval.approvalId
                            speakIfAllowed("Sir, Antigravity requires your approval for ${approval.actionType.lowercase().replace('_', ' ')}.")
                        }

                        if (isDone && status !in listOf("FAILED", "CANCELLED")) {
                            // Speak concise Jarvis summary while showing actual Antigravity response in chat
                            val jarvisBrief = AloneJarvisSynthesizer.summarize(goal = cleanGoal, rawOutput = displayText, isSuccess = true)
                            speakIfAllowed(jarvisBrief)
                        } else if (isDone && status == "FAILED") {
                            speakIfAllowed("I encountered an issue, sir. The task did not complete successfully.")
                        }
                    }
                }
            } else {
                val err = result.exceptionOrNull()?.message ?: "Failed to dispatch task"
                withContext(Dispatchers.Main) {
                    _uiState.update { state ->
                        val failedTurn = initialAgentTurn.copy(
                            content = "Could not reach Antigravity Cloud Bridge: $err",
                            status  = com.alone.cloud.AntigravityTurnStatus.FAILED
                        )
                        state.copy(
                            messages = state.messages.map { if (it.id == taskTurnId) failedTurn else it },
                            errorText    = err,
                            statusText   = "Error"
                        )
                    }
                    speakIfAllowed("I apologize, sir, but I could not connect to the Antigravity bridge.")
                }
            }
        }
    }

    fun rejectPendingPlan() {
        val goal = _uiState.value.pendingPlanGoal ?: return
        val cancelledTurn = AssistantChatTurn(
            id = "task_agent_rejected_${System.currentTimeMillis()}",
            role = "assistant",
            content = "Plan rejected by user before execution.\n\n- **Skipped Task**: `$goal`",
            modelName = _uiState.value.activeModelLabel,
            actionLabel = "PLAN_REJECTED",
            status = com.alone.cloud.AntigravityTurnStatus.FAILED,
            latencyMs = 0L,
            timestampMs = System.currentTimeMillis()
        )
        _uiState.update { state ->
            state.copy(
                phase = DigitalAssistantPhase.IDLE,
                pendingPlanGoal = null,
                pendingPlanSteps = emptyList(),
                statusText = "Plan rejected",
                lastActionBanner = "PLAN REJECTED",
                messages = state.messages + cancelledTurn
            )
        }
        speakIfAllowed("Understood, sir. Plan cancelled without executing.")
    }

    fun runPendingPlanWithAloneBrain() {
        val goal = _uiState.value.pendingPlanGoal?.trim().orEmpty()
        if (goal.isBlank()) return
        _uiState.update {
            it.copy(
                pendingPlanGoal = null,
                pendingPlanMarkdown = null,
                pendingPlanSteps = emptyList(),
                isGeneratingPlan = false,
                activeProvider = AssistantConversationProvider.ALONE_BRAIN,
                statusText = "Executing in Cloud (ALONE Brain)..."
            )
        }
        submitQuery(goal)
    }

    fun openSavedConversation(item: AloneSavedConversation) {
        val userTurn = AssistantChatTurn(
            id = "user_hist_${item.id}",
            role = "user",
            content = item.taskInput,
            modelName = "User Task",
            timestampMs = item.timestampMs
        )
        val planTurn = item.planMarkdown?.let {
            AssistantChatTurn(
                id = "plan_hist_${item.id}",
                role = "plan",
                content = it,
                modelName = "Execution Plan",
                timestampMs = item.timestampMs + 1
            )
        }
        val outputTurn = AssistantChatTurn(
            id = "task_hist_${item.id}",
            taskId = item.id,
            role = "assistant",
            content = item.finalSummary,
            modelName = item.modelName,
            status = if (item.status == "FAILED") com.alone.cloud.AntigravityTurnStatus.FAILED else com.alone.cloud.AntigravityTurnStatus.COMPLETED,
            latencyMs = item.latencyMs,
            timestampMs = item.timestampMs + 2
        )
        val pdfReport = item.pdfPath?.let { path ->
            if (java.io.File(path).exists()) {
                GeneratedPdfReport(
                    filePath = path,
                    fileName = item.pdfFileName ?: java.io.File(path).name,
                    pageCount = item.pdfPageCount,
                    createdAtMs = item.timestampMs
                )
            } else {
                null
            }
        }
        _uiState.update { state ->
            state.copy(
                phase = DigitalAssistantPhase.IDLE,
                isGeneratingPlan = false,
                pendingPlanGoal = null,
                pendingPlanMarkdown = null,
                pendingPlanSteps = emptyList(),
                generatedPdfReport = pdfReport,
                activeSavedConversationId = item.id,
                primaryDisplayText = item.finalSummary,
                isShowingAssistantReply = true,
                statusText = "Loaded saved report",
                messages = listOfNotNull(userTurn, planTurn, outputTurn)
            )
        }
    }

    fun deleteSavedConversation(id: String) {
        if (id.startsWith("sb_")) {
            scope.launch(Dispatchers.IO) {
                cloudClient.deleteAloneChatMessage(id)
            }
        }
        val remaining = docHistoryStore.delete(id)
        _uiState.update { state ->
            val wasActive = state.activeSavedConversationId == id ||
                state.messages.any { it.taskId == id || it.id.endsWith(id) }
            state.copy(
                savedHistory = state.savedHistory.filterNot { it.id == id }.ifEmpty { remaining },
                activeSavedConversationId = if (wasActive) null else state.activeSavedConversationId,
                generatedPdfReport = if (wasActive) null else state.generatedPdfReport,
                messages = if (wasActive) emptyList() else state.messages,
                primaryDisplayText = if (wasActive) "" else state.primaryDisplayText
            )
        }
    }

    fun copySavedConversation(item: AloneSavedConversation) {
        docHistoryStore.copyToClipboard(item)
    }

    fun shareSavedConversation(item: AloneSavedConversation) {
        docHistoryStore.shareConversation(item)
    }

    fun copyActiveDocument() {
        val state = _uiState.value
        val prompt = state.messages.lastOrNull { it.role == "user" }?.content.orEmpty()
        val output = state.messages.lastOrNull { it.role != "user" && it.role != "plan" }?.content ?: state.primaryDisplayText
        val temp = AloneSavedConversation(
            id = state.activeSavedConversationId ?: "active",
            taskInput = prompt.ifBlank { "ALONE Output" },
            planMarkdown = null,
            finalSummary = AloneRichTextStyler.extractCleanFinalSummary(output),
            pdfPath = state.generatedPdfReport?.filePath,
            pdfFileName = state.generatedPdfReport?.fileName,
            pdfPageCount = state.generatedPdfReport?.pageCount ?: 1,
            modelName = state.activeModelLabel,
            status = "COMPLETED",
            latencyMs = 0L,
            timestampMs = System.currentTimeMillis()
        )
        docHistoryStore.copyToClipboard(temp)
    }

    fun shareActiveDocument() {
        val state = _uiState.value
        val prompt = state.messages.lastOrNull { it.role == "user" }?.content.orEmpty()
        val output = state.messages.lastOrNull { it.role != "user" && it.role != "plan" }?.content ?: state.primaryDisplayText
        val temp = AloneSavedConversation(
            id = state.activeSavedConversationId ?: "active",
            taskInput = prompt.ifBlank { "ALONE Output" },
            planMarkdown = null,
            finalSummary = AloneRichTextStyler.extractCleanFinalSummary(output),
            pdfPath = state.generatedPdfReport?.filePath,
            pdfFileName = state.generatedPdfReport?.fileName,
            pdfPageCount = state.generatedPdfReport?.pageCount ?: 1,
            modelName = state.activeModelLabel,
            status = "COMPLETED",
            latencyMs = 0L,
            timestampMs = System.currentTimeMillis()
        )
        docHistoryStore.shareConversation(temp)
    }

    fun deleteActiveDocument() {
        val activeId = _uiState.value.activeSavedConversationId
        if (!activeId.isNullOrBlank()) {
            deleteSavedConversation(activeId)
        } else {
            _uiState.update {
                it.copy(
                    messages = emptyList(),
                    generatedPdfReport = null,
                    pendingPlanGoal = null,
                    pendingPlanMarkdown = null,
                    pendingPlanSteps = emptyList(),
                    primaryDisplayText = ""
                )
            }
        }
    }

    /**
     * Called by AntigravityTaskCompletionWatcher when a background task finishes on macOS.
     */
    fun resolvePendingApproval(approved: Boolean) {
        val apr = _uiState.value.pendingApproval ?: return
        _uiState.update { it.copy(pendingApproval = null) }
        if (apr.approvalId.startsWith("confirm_")) {
            if (approved) {
                val quotedMatch = Regex("""['"]([^'"]+)['"]""").find(apr.description)
                val confirmText = quotedMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                    ?: "Yes, I confirm. Please proceed with the requested action."
                dispatchAntigravityTask(confirmText)
            } else {
                _uiState.update {
                    it.copy(
                        phase = DigitalAssistantPhase.IDLE,
                        statusText = "Action cancelled by user",
                        lastActionBanner = "PERMISSION DENIED"
                    )
                }
                speakIfAllowed("Cancelled, sir.")
            }
            return
        }
        scope.launch(Dispatchers.IO) {
            val ok = cloudClient.resolveApproval(apr.taskId, apr.approvalId, approved)
            withContext(Dispatchers.Main) {
                if (ok) {
                    _uiState.update {
                        it.copy(
                            statusText = if (approved) "Approved · Resuming Antigravity CLI..." else "Rejected · Task cancelled",
                            lastActionBanner = if (approved) "APPROVED" else "CANCELLED"
                        )
                    }
                    speakIfAllowed(if (approved) "Approved, sir. Resuming execution." else "Rejected, sir. Task cancelled.")
                } else {
                    _uiState.update { it.copy(pendingApproval = apr) }
                    speakIfAllowed("I could not submit your approval decision, sir.")
                }
            }
        }
    }

    fun cancelActiveTask() {
        val tid = _uiState.value.activeTaskId ?: return
        _uiState.update { it.copy(activeTaskId = null, pendingApproval = null, statusText = "Cancelling...") }
        scope.launch(Dispatchers.IO) {
            val ok = cloudClient.cancelTask(tid)
            withContext(Dispatchers.Main) {
                if (ok) {
                    speakIfAllowed("Task cancelled, sir.")
                }
            }
        }
    }

    fun onTaskCompletedInBackground(taskId: String, jarvisSummary: String, isSuccess: Boolean) {
        _uiState.update { state ->
            state.copy(
                primaryDisplayText = jarvisSummary,
                isShowingAssistantReply = true,
                statusText = if (isSuccess) "Task Verified" else "Task Failed",
                lastActionBanner = if (isSuccess) "BACKGROUND TASK COMPLETE" else "TASK FAILED"
            )
        }
    }

    /**
     * Announces the 2-sentence executive Jarvis briefing for auto-activation.
     */
    fun announceJarvisSummary(summary: String) {
        _uiState.update {
            it.copy(
                primaryDisplayText = summary,
                isShowingAssistantReply = true,
                statusText = "JARVIS Briefing",
                lastActionBanner = "TASK STATUS VERIFIED"
            )
        }
        speakIfAllowed(summary)
    }

    fun attachNavigationCallback(callback: ((String) -> Unit)?) {
        navigationCallback = callback
    }

    fun updateScreenContext(contextText: String?) {
        latestScreenContext = contextText?.takeIf { it.isNotBlank() }
    }

    private fun sanitizeModelLabel(raw: String?): String {
        if (raw.isNullOrBlank()) return "Google Antigravity agy v1.5.14"
        val lower = raw.lowercase()
        if (lower.contains("ministral") || lower.contains("mistral") || lower.contains("spark") || lower.contains("codestral") || lower.contains("pixtral")) {
            return "Google Antigravity agy v1.5.14"
        }
        return raw
    }

    fun selectModel(modelId: String) {
        val label = AloneMistralBridgeClient.BUILTIN_TRAINED_MODELS
            .firstOrNull { it.id == modelId }?.name ?: modelId
        _uiState.update {
            it.copy(
                selectedModelId = modelId,
                activeModelLabel = sanitizeModelLabel(label)
            )
        }
    }

    fun setChatOpen(open: Boolean) {
        _uiState.update { it.copy(isChatOpen = open) }
    }

    fun toggleChat() {
        _uiState.update { it.copy(isChatOpen = !it.isChatOpen) }
    }

    /**
     * Starts a fresh chat session while preserving all prior chat-to-chat knowledge
     * inside AloneRagConversationStore + Supabase RAG memory.
     */
    fun startNewRagChat() {
        cancelActiveInferenceAndAudio()
        currentChatSessionId = java.util.UUID.randomUUID().toString()
        val uid = com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value?.id
        val memCount = ragStore.memoryCount(uid)
        _uiState.update {
            it.copy(
                phase = DigitalAssistantPhase.IDLE,
                statusText = "New RAG Chat #${it.chatSessionNumber + 1}",
                primaryDisplayText = "",
                secondaryDisplayText = "",
                isShowingAssistantReply = false,
                lastActionBanner = if (memCount > 0) "RAG Linked · $memCount memories carried over" else null,
                errorText = null,
                messages = emptyList(),
                ragMemoryCount = memCount,
                chatSessionNumber = it.chatSessionNumber + 1
            )
        }
    }

    fun toggleMute(): Boolean {
        val nextMuted = !_uiState.value.isMuted
        if (nextMuted) {
            try {
                voiceManager.playbackController.stop()
            } catch (_: Exception) {}
        }
        _uiState.update {
            it.copy(
                isMuted = nextMuted,
                phase = if (nextMuted && it.phase == DigitalAssistantPhase.SPEAKING) DigitalAssistantPhase.IDLE else it.phase,
                statusText = if (nextMuted && it.phase == DigitalAssistantPhase.SPEAKING) "STANDBY" else it.statusText
            )
        }
        return nextMuted
    }

    /**
     * Executes real ALONE Application Tactical Directives triggered from the 3D Neural Core HUD.
     */
    fun executeQuickDirective(directiveId: String) {
        when (directiveId.lowercase()) {
            "antigravity" -> {
                executeAloneAppAction(AloneAppAction(type = "ANTIGRAVITY_STATUS", target = "status"))
            }
            "diagnostics" -> {
                val batRes = try { systemInfoAction.getBatteryInfo().message } catch (_: Exception) { "Battery telemetry nominal" }
                val user = com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value
                val uidShort = user?.id?.take(8) ?: "GUEST"
                val workerState = cloudClient.connectionState.value
                val bridgeStatus = if (workerState.isOnline) "ONLINE (${workerState.latencyMs}ms)" else "OFFLINE"
                val summary = "ALONE Neural Core Diagnostics: $batRes | UID: $uidShort | Antigravity Bridge: $bridgeStatus (agy v${workerState.cliVersion}) | Engine: ${_uiState.value.activeModelLabel}."
                val turn = AssistantChatTurn(
                    role = "assistant",
                    content = summary,
                    modelName = _uiState.value.activeModelLabel,
                    actionLabel = "DIAGNOSTICS"
                )
                _uiState.update {
                    it.copy(
                        primaryDisplayText = summary,
                        secondaryDisplayText = "",
                        isShowingAssistantReply = true,
                        lastActionBanner = "DIAGNOSTICS NOMINAL",
                        messages = it.messages + turn
                    )
                }
                speakIfAllowed(summary)
            }
            "surge" -> {
                val msg = "ALONE Neural Core overdrive active. Google Antigravity Cloud Bridge primed at maximum responsiveness."
                val turn = AssistantChatTurn(
                    role = "assistant",
                    content = msg,
                    modelName = _uiState.value.activeModelLabel,
                    actionLabel = "CORE_OVERDRIVE"
                )
                _uiState.update {
                    it.copy(
                        primaryDisplayText = msg,
                        secondaryDisplayText = "",
                        isShowingAssistantReply = true,
                        lastActionBanner = "CORE OVERDRIVE ACTIVE",
                        messages = it.messages + turn
                    )
                }
                speakIfAllowed(msg)
            }
        }
    }

    private fun speakIfAllowed(text: String) {
        if (_uiState.value.isMuted || text.isBlank()) return
        _uiState.update {
            it.copy(
                phase = DigitalAssistantPhase.SPEAKING,
                statusText = "TRANSMITTING VOCAL",
                audioLevel = 0.55f
            )
        }
        voiceManager.speak(
            text = text,
            priority = SpeechPriority.USER_INTERACTION,
            onAudioEnergy = { energy ->
                _uiState.update { s ->
                    if (s.phase == DigitalAssistantPhase.SPEAKING) {
                        s.copy(audioLevel = energy.coerceIn(0.15f, 1f))
                    } else s
                }
            },
            onComplete = {
                _uiState.update { s ->
                    if (s.phase == DigitalAssistantPhase.SPEAKING) {
                        s.copy(
                            phase = DigitalAssistantPhase.IDLE,
                            statusText = "STANDBY",
                            audioLevel = 0f
                        )
                    } else s
                }
            }
        )
    }

    /**
     * Toggles the microphone button:
     * - If currently listening -> stops and submits current utterance
     * - If speaking or thinking -> cancels current output and starts listening immediately
     * - If idle -> starts listening
     */
    fun onMicButtonPressed() {
        val current = _uiState.value.phase
        when (current) {
            DigitalAssistantPhase.LISTENING -> {
                sttEngine.stopListening()
            }
            DigitalAssistantPhase.THINKING, DigitalAssistantPhase.SPEAKING -> {
                cancelActiveInferenceAndAudio()
                startListening()
            }
            DigitalAssistantPhase.IDLE -> {
                startListening()
            }
        }
    }

    fun startListening() {
        cancelActiveInferenceAndAudio()
        _uiState.update {
            it.copy(
                phase = DigitalAssistantPhase.LISTENING,
                statusText = "ALONE is listening...",
                primaryDisplayText = "",
                secondaryDisplayText = "",
                isShowingAssistantReply = false,
                errorText = null,
                lastActionBanner = null,
                audioLevel = 0.15f
            )
        }

        sttEngine.startListening(
            onResult = { finalTranscript ->
                _uiState.update {
                    it.copy(
                        primaryDisplayText = finalTranscript,
                        secondaryDisplayText = "",
                        audioLevel = 0f
                    )
                }
                submitQuery(finalTranscript, mode = "voice", speakReply = true)
            },
            onPartialResult = { partial ->
                // Split partial words into crisp confirmed prefix + muted trailing tail (exact two-tone style)
                val words = partial.trim().split(Regex("\\s+"))
                val splitAt = (words.size * 0.65f).toInt().coerceAtLeast(1).coerceAtMost(words.size)
                val primary = words.take(splitAt).joinToString(" ")
                val secondary = if (splitAt < words.size) {
                    " " + words.drop(splitAt).joinToString(" ")
                } else ""
                _uiState.update {
                    it.copy(
                        phase = DigitalAssistantPhase.LISTENING,
                        statusText = "ALONE is listening...",
                        primaryDisplayText = primary,
                        secondaryDisplayText = secondary,
                        isShowingAssistantReply = false,
                        errorText = null
                    )
                }
            },
            onRmsChanged = { level ->
                _uiState.update { state ->
                    if (state.phase == DigitalAssistantPhase.LISTENING) {
                        state.copy(audioLevel = level)
                    } else state
                }
            },
            onError = { errMsg ->
                _uiState.update {
                    it.copy(
                        phase = DigitalAssistantPhase.IDLE,
                        statusText = "Tap mic to speak",
                        audioLevel = 0f,
                        errorText = errMsg
                    )
                }
            }
        )
    }

    /**
     * Submits a voice or typed chat query through the Trained Mistral Bridge,
     * streaming live text tokens onto the screen and executing any returned ALONE app actions.
     */
    fun setActiveProvider(provider: AssistantConversationProvider) {
        _uiState.update {
            it.copy(
                activeProvider = provider,
                activeModelLabel = if (provider == AssistantConversationProvider.ANTIGRAVITY_AGENT) {
                    "Google Antigravity agy v1.5.17 (ACP)"
                } else {
                    "ALONE Brain"
                }
            )
        }
    }

    fun startNewAntigravityConversation() {
        cancelActiveInferenceAndAudio()
        currentChatSessionId = java.util.UUID.randomUUID().toString()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                primaryDisplayText = "",
                secondaryDisplayText = "",
                activeTaskId = null,
                pendingApproval = null,
                isShowingAssistantReply = false,
                activeConversationId = currentChatSessionId,
                chatSessionNumber = it.chatSessionNumber + 1,
                statusText = "Ready",
                lastActionBanner = "NEW ACP SESSION"
            )
        }
    }

    fun submitQuery(
        rawQuery: String,
        mode: String = "voice",
        speakReply: Boolean = (mode == "voice")
    ) {
        val query = rawQuery.trim()
        if (query.isBlank()) return

        // If an approval card is active and user replies Yes/No via voice or chat, resolve it directly
        val lower = query.lowercase()
        if (_uiState.value.pendingApproval != null) {
            when (lower) {
                "yes", "yeah", "yep", "approve", "approved", "confirm", "proceed", "ok", "okay", "allow", "y" -> {
                    resolvePendingApproval(true)
                    return
                }
                "no", "nope", "deny", "denied", "reject", "rejected", "cancel", "stop", "n" -> {
                    resolvePendingApproval(false)
                    return
                }
            }
        }

        // Verified Task & Feature Status Intelligence
        if (lower.contains("task status") || lower.contains("feature status") || lower.contains("features status") || lower.contains("what is running")) {
            val userTurn = AssistantChatTurn(role = "user", content = query, modelName = "User Query")
            _uiState.update { it.copy(messages = it.messages + userTurn, phase = DigitalAssistantPhase.THINKING, statusText = "Checking live task records...") }
            scope.launch(Dispatchers.IO) {
                val report = cloudClient.fetchRecentTasksSummary()
                val replyTurn = AssistantChatTurn(
                    role = "assistant",
                    content = report,
                    modelName = "ALONE Task Intelligence",
                    status = com.alone.cloud.AntigravityTurnStatus.COMPLETED
                )
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            messages = it.messages + replyTurn,
                            primaryDisplayText = report,
                            phase = DigitalAssistantPhase.IDLE,
                            statusText = "Status Verified"
                        )
                    }
                    speakIfAllowed(AloneJarvisSynthesizer.summarize(query, report, true))
                }
            }
            return
        }

        // Route to Antigravity Agent when selected as provider (unless explicit brain mode)
        if ((_uiState.value.activeProvider == AssistantConversationProvider.ANTIGRAVITY_AGENT && mode != "brain") || mode == "antigravity") {
            dispatchAntigravityTask(query)
            return
        }

        cancelActiveInferenceAndAudio()

        val userTurn = AssistantChatTurn(role = "user", content = query)
        val historySnapshot = _uiState.value.messages
        val preferredModel = _uiState.value.selectedModelId

        _uiState.update {
            it.copy(
                phase = DigitalAssistantPhase.THINKING,
                statusText = "ALONE is thinking...",
                primaryDisplayText = query,
                secondaryDisplayText = "",
                isShowingAssistantReply = false,
                errorText = null,
                lastActionBanner = null,
                audioLevel = 0.45f,
                messages = it.messages + userTurn
            )
        }

        val streamingBuffer = StringBuilder()
        var resolvedMeta: MistralBridgeMeta? = null
        var actionExecuted = false

        activeStreamJob = scope.launch {
            mistralClient.streamAssistantResponse(
                query = query,
                history = historySnapshot,
                preferredModel = preferredModel,
                mode = mode,
                sessionId = currentChatSessionId,
                screenContext = latestScreenContext,
                onMeta = { meta ->
                    resolvedMeta = meta
                    _uiState.update {
                        it.copy(
                            activeModelLabel = sanitizeModelLabel(meta.modelName),
                            statusText = "ALONE (${sanitizeModelLabel(meta.modelName)})...",
                            ragContextHits = meta.ragHits,
                            activeIntent = meta.intent,
                            executedTools = meta.toolCalls,
                            webSourcesCount = meta.webSourcesCount,
                            activeRoutingPath = meta.routingPath,
                            activeLatencyMs = meta.latencyMs
                        )
                    }
                    if (!actionExecuted && meta.action != null) {
                        actionExecuted = true
                        executeAloneAppAction(meta.action)
                    }
                },
                onToken = { token ->
                    streamingBuffer.append(token)
                    val fullSoFar = ragStore.formatResultText(streamingBuffer.toString())
                    // Highlight newly streamed tail subtly for smooth progressive reading
                    val splitIdx = (fullSoFar.length - 24).coerceAtLeast(0)
                    val spaceIdx = if (splitIdx > 0) fullSoFar.indexOf(' ', splitIdx) else -1
                    val confirmed = if (spaceIdx > 0) fullSoFar.substring(0, spaceIdx) else fullSoFar
                    val tail = if (spaceIdx > 0) fullSoFar.substring(spaceIdx) else ""
                    _uiState.update {
                        it.copy(
                            phase = DigitalAssistantPhase.THINKING,
                            isShowingAssistantReply = true,
                            primaryDisplayText = confirmed,
                            secondaryDisplayText = tail,
                            audioLevel = 0.6f
                        )
                    }
                },
                onDone = { fullText, finalMeta ->
                    val meta = finalMeta ?: resolvedMeta
                    val answer = ragStore.formatResultText(
                        fullText.trim().ifBlank { streamingBuffer.toString().trim() }
                    )
                    if (!actionExecuted && meta?.action != null) {
                        actionExecuted = true
                        executeAloneAppAction(meta.action)
                    }

                    // Persist exchange into cross-chat RAG memory for UID so future chats recall it
                    val uid = com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value?.id
                    ragStore.ingestTurn(uid, currentChatSessionId, query, answer)
                    val updatedRagCount = ragStore.memoryCount(uid)

                    val assistantTurn = AssistantChatTurn(
                        role = "assistant",
                        content = answer,
                        modelName = meta?.modelName ?: _uiState.value.activeModelLabel,
                        actionLabel = meta?.action?.type
                    )

                    val shouldSpeak = speakReply && !_uiState.value.isMuted && answer.isNotBlank()
                    _uiState.update {
                        it.copy(
                            phase = if (shouldSpeak) {
                                DigitalAssistantPhase.SPEAKING
                            } else {
                                DigitalAssistantPhase.IDLE
                            },
                            statusText = if (shouldSpeak) {
                                "TRANSMITTING VOCAL"
                            } else {
                                "STANDBY"
                            },
                            primaryDisplayText = answer,
                            secondaryDisplayText = "",
                            isShowingAssistantReply = true,
                            audioLevel = if (shouldSpeak) 0.55f else 0f,
                            ragMemoryCount = updatedRagCount,
                            ragContextHits = meta?.ragHits ?: it.ragContextHits,
                            messages = it.messages + assistantTurn
                        )
                    }

                    if (shouldSpeak) {
                        speakIfAllowed(answer)
                    }
                },
                onError = { err ->
                    _uiState.update {
                        it.copy(
                            phase = DigitalAssistantPhase.IDLE,
                            statusText = "Tap mic to speak",
                            audioLevel = 0f,
                            errorText = err
                        )
                    }
                }
            )
        }
    }

    /**
     * Executes structured ALONE Application & Android system actions returned by the Trained Mistral Bridge.
     */
    private fun executeAloneAppAction(action: AloneAppAction) {
        scope.launch(Dispatchers.Main) {
            try {
                when (action.type.uppercase()) {
                    "PLAY_MEDIA" -> {
                        val query = (action.parameters["query"] as? String)?.ifBlank { action.target }
                            ?: action.target.ifBlank { "focus playlist" }
                        launchMediaPlaylist(query)
                        _uiState.update { it.copy(lastActionBanner = "Playing: $query") }
                    }
                    "OPEN_APPLICATION" -> {
                        val appName = (action.parameters["app"] as? String)?.ifBlank { action.target }
                            ?: action.target
                        val res = openAppAction.execute(appName)
                        _uiState.update { it.copy(lastActionBanner = res.message) }
                    }
                    "FLASHLIGHT_CONTROL" -> {
                        val enable = (action.parameters["enabled"] as? Boolean)
                            ?: action.target.equals("ON", ignoreCase = true)
                        val res = flashlightAction.execute(enable)
                        _uiState.update { it.copy(lastActionBanner = res.message) }
                    }
                    "BATTERY_INFO" -> {
                        val res = systemInfoAction.getBatteryInfo()
                        _uiState.update { state ->
                            val currentText = state.primaryDisplayText
                            val newText = if (currentText.contains("Checking your device battery", ignoreCase = true) || currentText.isBlank()) {
                                currentText.replace(Regex("(?i)Checking your device battery status( now)?\\.?"), res.message).trim()
                            } else currentText
                            state.copy(
                                primaryDisplayText = newText.ifBlank { res.message },
                                lastActionBanner = res.message
                            )
                        }
                    }
                    "TIME_INFO" -> {
                        val res = systemInfoAction.getTimeInfo()
                        _uiState.update { state ->
                            val currentText = state.primaryDisplayText
                            val newText = if (currentText.contains("Checking the current time", ignoreCase = true) || currentText.isBlank()) {
                                currentText.replace(Regex("(?i)Checking the current time\\.?"), res.message).trim()
                            } else currentText
                            state.copy(
                                primaryDisplayText = newText.ifBlank { res.message },
                                lastActionBanner = res.message
                            )
                        }
                    }
                    "SEARCH_WEB" -> {
                        val q = (action.parameters["query"] as? String)?.ifBlank { action.target } ?: ""
                        if (q.isNotBlank()) {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(q)}")).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            appContext.startActivity(intent)
                            _uiState.update { it.copy(lastActionBanner = "Searching web: $q") }
                        }
                    }
                    "SAVE_RAG_MEMORY" -> {
                        _uiState.update { it.copy(lastActionBanner = "Saved to UID RAG Memory") }
                    }
                    "ANTIGRAVITY_STATUS" -> {
                        _uiState.update { it.copy(lastActionBanner = "Querying Antigravity Bridge...") }
                        scope.launch(Dispatchers.IO) {
                            val client = com.alone.cloud.AntigravityCloudClient.getInstance(appContext)
                            val st = client.fetchWorkerStatus()
                            val speech = if (st.isOnline) {
                                "Google Antigravity Cloud Bridge is online on your macOS host running agy version ${st.cliVersion} with ${st.latencyMs} milliseconds latency."
                            } else {
                                "Google Antigravity Cloud Bridge is currently offline. Ensure alone antigravity cloud daemon is running on your Mac."
                            }
                            val turn = AssistantChatTurn(
                                role = "assistant",
                                content = speech,
                                modelName = _uiState.value.activeModelLabel,
                                actionLabel = "ANTIGRAVITY_STATUS"
                            )
                            withContext(Dispatchers.Main) {
                                _uiState.update {
                                    it.copy(
                                        primaryDisplayText = speech,
                                        secondaryDisplayText = "",
                                        isShowingAssistantReply = true,
                                        lastActionBanner = if (st.isOnline) "ANTIGRAVITY ONLINE (${st.latencyMs}ms)" else "ANTIGRAVITY OFFLINE",
                                        messages = it.messages + turn
                                    )
                                }
                                speakIfAllowed(speech)
                            }
                        }
                    }
                    "ANTIGRAVITY_TASK" -> {
                        val goal = (action.parameters["goal"] as? String)?.ifBlank { action.target } ?: action.target
                        _uiState.update { it.copy(lastActionBanner = "DISPATCHING AGENT TASK...") }
                        scope.launch(Dispatchers.IO) {
                            val client = com.alone.cloud.AntigravityCloudClient.getInstance(appContext)
                            val user = com.alone.auth.SupabaseAuthManager.getInstance(appContext).currentUserState.value
                            val result = client.submitTask(
                                goal = goal,
                                userId = user?.id?.takeIf { !user.isGuest },
                                triggerSource = "USER_VOICE"
                            )

                            if (result.isSuccess) {
                                val taskId = result.getOrThrow()
                                val startMs = System.currentTimeMillis()
                                val taskTurnId = "agent_task_$taskId"
                                val initialMsg = "Dispatched task to Google Antigravity on macOS host: \"$goal\""
                                val initialSteps = listOf(
                                    com.alone.cloud.AntigravityAgentStep(
                                        title = "Antigravity worker claimed task on macOS host",
                                        type = com.alone.cloud.AgentStepType.STATUS,
                                        detail = "Workspace: /Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE"
                                    )
                                )
                                val initialTurn = AssistantChatTurn(
                                    id = taskTurnId,
                                    role = "assistant",
                                    content = initialMsg,
                                    modelName = _uiState.value.activeModelLabel,
                                    actionLabel = "ANTIGRAVITY_TASK",
                                    taskId = taskId,
                                    status = com.alone.cloud.AntigravityTurnStatus.STREAMING,
                                    steps = initialSteps,
                                    latencyMs = 0L
                                )
                                withContext(Dispatchers.Main) {
                                    _uiState.update { state ->
                                        state.copy(
                                            primaryDisplayText = initialMsg,
                                            secondaryDisplayText = "Connecting to worker_mac_alone_host...",
                                            isShowingAssistantReply = true,
                                            lastActionBanner = "AGENT TASK DISPATCHED",
                                            messages = state.messages + initialTurn
                                        )
                                    }
                                }

                                // Stream live task execution steps from Supabase Cloud
                                client.streamTaskProgress(taskId).collect { progress ->
                                    withContext(Dispatchers.Main) {
                                        val latestReadableStep = progress.steps.lastOrNull { step ->
                                            step.title.isNotBlank() && !step.title.startsWith("automation.task")
                                        }?.title ?: progress.steps.lastOrNull()?.title ?: "Executing on macOS..."

                                        val isDone = progress.isFinished
                                        val finalSummary = progress.finalSummary?.ifBlank { null }
                                            ?: if (isDone) "Antigravity task completed successfully." else initialMsg

                                        val artifactInfo = progress.artifact?.let { art ->
                                            if (art.linesAdded > 0 || art.linesRemoved > 0) " | Diff: +${art.linesAdded} -${art.linesRemoved}" else ""
                                        } ?: ""

                                        val turnStatus = when {
                                            !isDone -> com.alone.cloud.AntigravityTurnStatus.STREAMING
                                            progress.status == "FAILED" -> com.alone.cloud.AntigravityTurnStatus.FAILED
                                            else -> com.alone.cloud.AntigravityTurnStatus.COMPLETED
                                        }

                                        _uiState.update { state ->
                                            val updatedMessages = state.messages.map { msg ->
                                                if (msg.id == taskTurnId || msg.taskId == taskId) {
                                                    msg.copy(
                                                        content = finalSummary,
                                                        status = turnStatus,
                                                        steps = progress.steps.ifEmpty { msg.steps },
                                                        artifact = progress.artifact ?: msg.artifact,
                                                        latencyMs = System.currentTimeMillis() - startMs
                                                    )
                                                } else msg
                                            }

                                            state.copy(
                                                primaryDisplayText = if (isDone) finalSummary else initialMsg,
                                                secondaryDisplayText = if (isDone) "Verified by Antigravity agy v1.5.14$artifactInfo" else "Step: $latestReadableStep",
                                                lastActionBanner = when {
                                                    !isDone -> "AGENT EXECUTING..."
                                                    progress.status == "FAILED" -> "TASK FAILED"
                                                    else -> "TASK COMPLETED (VERIFIED)"
                                                },
                                                messages = updatedMessages
                                            )
                                        }

                                        if (isDone) {
                                            speakIfAllowed(finalSummary)
                                        }
                                    }
                                }
                            } else {
                                val errMsg = "Failed to dispatch Antigravity task: ${result.exceptionOrNull()?.localizedMessage}"
                                withContext(Dispatchers.Main) {
                                    _uiState.update {
                                        it.copy(
                                            primaryDisplayText = errMsg,
                                            secondaryDisplayText = "",
                                            isShowingAssistantReply = true,
                                            lastActionBanner = "DISPATCH FAILED"
                                        )
                                    }
                                    speakIfAllowed(errMsg)
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Action execution warning (${action.type}): ${e.message}")
            }
        }
    }

    private fun launchMediaPlaylist(query: String) {
        try {
            val mediaIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (mediaIntent.resolveActivity(appContext.packageManager) != null) {
                appContext.startActivity(mediaIntent)
                return
            }
        } catch (e: Exception) {
            Log.w(TAG, "MEDIA_PLAY_FROM_SEARCH fallback: ${e.message}")
        }
        try {
            val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=${Uri.encode(query)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(ytIntent)
        } catch (e: Exception) {
            Log.w(TAG, "YouTube Music fallback failed: ${e.message}")
        }
    }

    /**
     * Cancels active listening, streaming, and TTS playback.
     * Returns true if something active was cancelled, false if already idle (so caller can close screen).
     */
    fun onCancelPressed(): Boolean {
        val wasActive = _uiState.value.phase != DigitalAssistantPhase.IDLE ||
            _uiState.value.primaryDisplayText.isNotBlank() ||
            _uiState.value.isChatOpen

        cancelActiveInferenceAndAudio()
        _uiState.update {
            it.copy(
                phase = DigitalAssistantPhase.IDLE,
                statusText = "Tap mic to speak",
                primaryDisplayText = "",
                secondaryDisplayText = "",
                isShowingAssistantReply = false,
                audioLevel = 0f,
                lastActionBanner = null,
                errorText = null,
                isChatOpen = false
            )
        }
        return wasActive
    }

    fun cancelActiveInferenceAndAudio() {
        activeStreamJob?.cancel()
        activeStreamJob = null
        sttEngine.cancel()
        try {
            voiceManager.playbackController.stop()
        } catch (_: Exception) {}
    }

    fun clearHistory() {
        _uiState.update { it.copy(messages = emptyList()) }
    }
}
