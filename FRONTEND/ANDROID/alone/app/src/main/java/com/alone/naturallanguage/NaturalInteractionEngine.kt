package com.alone.naturallanguage

import android.content.Context
import com.alone.agent.AgentOrchestrator
import com.alone.naturallanguage.models.*
import com.alone.naturallanguage.provider.HybridLanguageProvider
import com.alone.naturallanguage.provider.LanguageModelProvider
import com.alone.voice.VoiceLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Natural Interaction Engine — Core brain orchestrator for ALONE.
 * Drives the GPT-6 style pipeline:
 * UserMessage
 * ➔ ConversationContext
 * ➔ Intent + Goal + Entities
 * ➔ Decision Engine
 * ➔ Action Planner
 * ➔ Agent Execution Loop (Observe ➔ Act ➔ Verify)
 * ➔ TaskContext + State
 * ➔ Natural Response Intelligence
 * ➔ NaturalResponse
 */
class NaturalInteractionEngine(
    private val context: Context? = null,
    val languageProvider: LanguageModelProvider = HybridLanguageProvider(),
    val conversationManager: ConversationManager = ConversationManager(),
    val intentDetector: IntentDetector = IntentDetector(languageProvider),
    val entityExtractor: EntityExtractor = EntityExtractor(),
    val goalResolver: GoalResolver = GoalResolver(),
    val decisionEngine: DecisionEngine = DecisionEngine(),
    val actionPlanner: ActionPlanner = ActionPlanner(languageProvider),
    val agentOrchestrator: AgentOrchestrator? = if (context != null) AgentOrchestrator(context) else null,
    val responseIntelligence: NaturalResponseIntelligence = DefaultNaturalResponseIntelligence(languageProvider)
) {

    private val executionMutex = Mutex()
    private var activeTaskJob: Job? = null
    var activeTaskContext: TaskContext? = null
        private set

    suspend fun handleMessage(message: UserMessage): NaturalResponse = executionMutex.withLock {
        val trimmed = message.text.trim()
        VoiceLogger.nlp("=== NaturalInteractionEngine: Handling \"$trimmed\" (source=${message.source}) ===")

        val convContext = conversationManager.contextManager.context

        // 1. Pre-check: Immediate Cancellation ("Stop", "Cancel", "Never mind")
        if (isCancellationQuery(trimmed)) {
            VoiceLogger.agent("Immediate cancellation requested by user.")
            activeTaskJob?.cancel()
            activeTaskJob = null
            val cancelledTask = (activeTaskContext ?: TaskContext(
                userRequest = trimmed,
                inferredGoal = "Cancel active task",
                conversationContext = convContext,
                currentState = TaskState.CANCELLED
            )).copy(currentState = TaskState.CANCELLED)
            activeTaskContext = null
            val response = responseIntelligence.generateResponse(message, convContext, cancelledTask)
            conversationManager.recordAssistantTurn(response.text)
            return@withLock response
        }

        // 2. Intent Detection & Entity Extraction
        val rawIntent = intentDetector.detectIntent(trimmed, convContext)
        val extractedEntities = entityExtractor.extractEntities(trimmed)
        val intent = rawIntent.copy(entities = rawIntent.entities + extractedEntities)

        // Record User Turn in active conversational memory
        conversationManager.recordUserTurn(trimmed, intent)

        // 3. Goal Resolution (supports mid-task modification "Actually...", repeats "Do that again", etc.)
        val goal = goalResolver.resolveGoal(message, intent, convContext)
        VoiceLogger.nlp("Resolved Goal: \"${goal.description}\" (isModified=${goal.isModified})")

        // 4. Decision Engine (ANSWER, ASK, ACT, SEARCH, CONTINUE, CANCEL, MODIFY)
        val decision = decisionEngine.decide(message, intent, goal, convContext)
        VoiceLogger.nlp("Decision Engine Output: ${decision.type}")

        when (decision.type) {
            DecisionType.CANCEL -> {
                activeTaskJob?.cancel()
                activeTaskJob = null
                activeTaskContext = null
                val response = NaturalResponse(
                    text = "Okay, I've stopped.",
                    mode = ResponseMode.CANCELLED,
                    shouldSpeak = true
                )
                conversationManager.recordAssistantTurn(response.text)
                return@withLock response
            }

            DecisionType.ASK -> {
                // One question rule
                val question = decision.clarificationQuestion ?: "Which option do you mean?"
                convContext.pendingQuestion = question
                val taskCtx = TaskContext(
                    userRequest = trimmed,
                    inferredGoal = goal.description,
                    conversationContext = convContext,
                    currentState = TaskState.WAITING_FOR_CLARIFICATION,
                    pendingQuestion = question
                )
                activeTaskContext = taskCtx
                val response = responseIntelligence.generateResponse(message, convContext, taskCtx)
                conversationManager.recordAssistantTurn(response.text)
                return@withLock response
            }

            DecisionType.ANSWER -> {
                // Conversational answer without invoking device tools
                val answerText = decision.directAnswer
                    ?: intent.directResponse
                    ?: languageProvider.understand(trimmed, convContext).directResponse
                    ?: "I'm here to help."

                val taskCtx = TaskContext(
                    userRequest = trimmed,
                    inferredGoal = goal.description,
                    conversationContext = convContext,
                    currentState = TaskState.COMPLETED,
                    finalResult = ActionResult.success("answer", answerText)
                )
                val response = responseIntelligence.generateResponse(message, convContext, taskCtx)
                conversationManager.recordAssistantTurn(response.text)
                return@withLock response
            }

            DecisionType.MODIFY -> {
                // Mid-task user correction: update goal, cancel previous pending steps, create fresh plan
                VoiceLogger.agent("Modifying current active task with new goal: ${goal.description}")
                activeTaskJob?.cancel()
            }

            DecisionType.ACT, DecisionType.SEARCH, DecisionType.CONTINUE -> {
                // Proceed with planned action
            }
        }

        // 5. Action Planning
        val plan = actionPlanner.createPlan(intent, convContext)
        VoiceLogger.agent("Generated ActionPlan: id=${plan.planId}, goal=\"${plan.goal}\", steps=${plan.steps.size}")

        var currentTaskState = TaskState.PLANNING
        var taskCtx = TaskContext(
            userRequest = trimmed,
            inferredGoal = goal.description,
            conversationContext = convContext,
            currentState = currentTaskState,
            actionPlan = plan
        )
        activeTaskContext = taskCtx

        // 6. Execute through Agent Orchestrator (Observe -> Act -> Verify)
        val orchestrator = agentOrchestrator
        val finalResult: ActionResult = if (orchestrator != null) {
            currentTaskState = TaskState.EXECUTING
            taskCtx = taskCtx.copy(currentState = currentTaskState)
            activeTaskContext = taskCtx

            orchestrator.executePlan(plan, convContext) { executionState ->
                // Map agent state updates to TaskState
                VoiceLogger.agent("Agent Execution State Update: $executionState")
            }
        } else {
            // Local fallback simulation if running in headless / test environment without Android Context
            simulateLocalPlanExecution(plan, convContext)
        }

        // 7. Update final Task State
        val finalState = when {
            finalResult.success && finalResult.isVerified -> TaskState.COMPLETED
            finalResult.success && !finalResult.isVerified -> TaskState.PARTIALLY_COMPLETED
            else -> TaskState.FAILED
        }

        convContext.recordActionExecution(plan.goal, finalResult)

        taskCtx = taskCtx.copy(
            currentState = finalState,
            finalResult = finalResult,
            toolResults = listOf(finalResult),
            verificationResults = listOf(finalResult.isVerified)
        )
        activeTaskContext = taskCtx

        // 8. Generate Natural Response
        val response = responseIntelligence.generateResponse(message, convContext, taskCtx)
        conversationManager.recordAssistantTurn(response.text)

        return@withLock response
    }

    private fun isCancellationQuery(text: String): Boolean {
        val lower = text.lowercase().trim().removeSuffix(".").removeSuffix("!").removeSuffix("?").trim()
        return lower in listOf("stop", "cancel", "never mind", "nevermind", "abort", "don't do that", "stop what you're doing") ||
            lower.startsWith("stop ") || lower.startsWith("cancel ")
    }

    private fun simulateLocalPlanExecution(plan: ActionPlan, context: ConversationContext): ActionResult {
        val keyStep = plan.steps.lastOrNull { it.toolName in listOf("click_element", "play_selection", "media_play", "type_text", "open_app", "get_battery", "get_storage_info", "read_screen") }
            ?: plan.steps.firstOrNull()
            ?: return ActionResult.success("noop", "Nothing to execute")

        val app = plan.targetApp ?: context.currentApplication
        return when (keyStep.toolName) {
            "open_app" -> ActionResult.success("open_app", "Opened $app", data = mapOf("appName" to (app ?: "")))
            "get_battery" -> ActionResult.success("get_battery", "82% battery", data = mapOf("level" to 82))
            "get_storage_info" -> ActionResult.success("get_storage_info", "64 GB available", data = mapOf("availableGb" to "64 GB", "totalGb" to "128 GB"))
            "toggle_wifi" -> ActionResult.success("toggle_wifi", "Wi-Fi is on", data = mapOf("enabled" to true))
            "toggle_flashlight" -> ActionResult.success("toggle_flashlight", "Flashlight on", data = mapOf("enabled" to true))
            "read_screen" -> ActionResult.success("read_screen", "Screen contents visible", data = mapOf("summary" to "On your screen, I see YouTube with search results."))
            "type_text" -> ActionResult.success("type_text", "Searched for ${plan.targetQuery}", data = mapOf("query" to (plan.targetQuery ?: "")))
            "play_selection", "media_play" -> ActionResult.success("play_selection", "Playing selection", data = mapOf("target" to (keyStep.parameters["target"] ?: plan.targetQuery ?: "selection")))
            "find_ui_element", "click_element" -> {
                val target = keyStep.parameters["target"] ?: keyStep.parameters["query"] ?: "search button"
                ActionResult.success("click_element", "Clicked element", data = mapOf("target" to target))
            }
            else -> ActionResult.success(keyStep.toolName, "Executed ${keyStep.description}")
        }
    }
}
