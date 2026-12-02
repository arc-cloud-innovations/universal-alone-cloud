package com.alone.brain

import com.alone.actions.ActionResult
import com.alone.actions.ActionRegistry
import com.alone.agent.screen.ApplicationSessionMemory
import com.alone.agent.screen.LiveScreenObserver
import com.alone.assistant.AssistantSession
import com.alone.brain.response.ConversationContext
import com.alone.brain.response.ConversationDebugLogger
import com.alone.brain.response.ExecutionTrace
import com.alone.brain.response.NaturalResponseEngine
import com.alone.brain.response.ResponseContext

class AloneBrain(
    private val mistralClient: MistralClient,
    private val actionRegistry: ActionRegistry,
    val brainGateway: BrainGateway = DefaultBrainGateway()
) {
    private val planner = CommandPlanner(actionRegistry)
    private val contextEngine = ConversationContext.instance

    suspend fun processCommand(userText: String, session: AssistantSession): Pair<ActionPlan, StructuredIntent> {
        // 1. First check if this is a contextual follow-up turn (e.g. "Open the first one", "Turn it off", "What is this?")
        val liveState = ApplicationSessionMemory.instance.currentCapabilityMap?.let {
            com.alone.agent.screen.LiveScreenState(
                packageName = it.packageName,
                appName = it.appName,
                screenTitle = it.screenTitle,
                elements = it.rawElements
            )
        } ?: com.alone.agent.screen.LiveScreenState()

        contextEngine.syncWithScreen(liveState)
        val contextualIntent = contextEngine.resolveFollowUp(userText, liveState)

        val intent = contextualIntent ?: mistralClient.queryIntent(userText)
        contextEngine.lastStructuredIntent = intent
        contextEngine.recordTurn("User", userText, intent.intent)

        val plan = planner.plan(intent, session)
        return Pair(plan, intent)
    }

    fun generateVoiceResponse(
        intent: StructuredIntent,
        result: ActionResult,
        verified: Boolean,
        userRequest: String = intent.raw_text
    ): String {
        val sessionMemory = ApplicationSessionMemory.instance
        val responseContext = ResponseContext(
            userRequest = userRequest,
            intent = intent,
            result = result,
            verified = verified,
            currentApp = sessionMemory.currentApp,
            currentScreen = sessionMemory.currentScreen,
            screenRole = sessionMemory.currentScreenRole,
            activeQuery = contextEngine.activeQuery
        )

        val naturalResponse = NaturalResponseEngine.generateResponse(responseContext)

        // Log complete execution trace in internal developer debug mode (Section DEBUG MODE)
        ConversationDebugLogger.logTrace(
            ExecutionTrace(
                userIntent = intent.intent,
                brainDecision = if (intent.intent != "UNKNOWN") "PLAN_AND_EXECUTE" else "FALLBACK",
                taskPlan = intent.intent,
                selectedTool = intent.target ?: "System",
                currentApp = sessionMemory.currentApp,
                currentScreen = sessionMemory.currentScreen,
                discoveredElement = intent.target ?: "None",
                action = (intent.parameters["action"] as? String) ?: intent.intent,
                result = if (result.success) "SUCCESS" else "FAILURE (${result.message})",
                verification = if (verified) "VERIFIED" else "UNVERIFIED",
                generatedResponse = naturalResponse
            )
        )

        // Record turn in conversation context
        contextEngine.recordTurn("ALONE", naturalResponse)
        contextEngine.previousAction = intent.intent
        contextEngine.lastActionResult = result

        return naturalResponse
    }
}
