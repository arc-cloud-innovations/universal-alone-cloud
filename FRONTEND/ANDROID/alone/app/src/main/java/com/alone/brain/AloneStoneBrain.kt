package com.alone.brain

import android.content.Context
import android.util.Log
import com.alone.actions.ActionRegistry
import com.alone.assistant.AssistantSession

/**
 * Concrete implementation of the ALONE Brain powered by STONE 1.0.
 * Bridges high-level Brain interface with the existing AloneBrain and StoneClient.
 * Zero external LLM dependencies.
 */
class AloneStoneBrain(
    private val stoneClient: StoneClient = StoneClient(),
    private val actionRegistry: ActionRegistry = ActionRegistry(),
    var agentLoop: com.alone.brain.agent.AloneAgentLoop? = null
) : Brain {

    companion object {
        private const val TAG = "AloneStoneBrain"
    }

    private val aloneBrain = AloneBrain(stoneClient, actionRegistry)

    override suspend fun understand(
        request: UserRequest,
        context: AssistantContext
    ): AgentPlan {
        Log.i(TAG, "STONE 1.0 Brain understanding request: \"${request.query}\"")

        // Map context to AssistantSession
        val session = AssistantSession(
            sessionId = "session_${System.currentTimeMillis()}"
        ).apply {
            rawQuery = request.query
            screenContextText = context.screenText
            hasScreenContext = context.screenText.isNotBlank() || context.hasScreenshot
        }

        val (plan, intent) = aloneBrain.processCommand(request.query, session)

        val steps = mutableListOf<String>()
        if (intent.intent != "UNKNOWN") {
            steps.add("Execute ${intent.intent} for ${intent.target ?: ""}")
            steps.add("Verify execution of ${intent.intent}")
        } else {
            steps.add("Synthesize informational answer via STONE 1.0")
        }

        return AgentPlan(
            isAllowed = true,
            steps = steps,
            targetIntent = intent.intent,
            targetParameter = intent.target ?: "",
            requiresConfirmation = intent.requires_confirmation
        )
    }

    override suspend fun executeConversation(
        request: UserRequest,
        context: AssistantContext
    ): AgentResponse {
        Log.i(TAG, "STONE 1.0 Brain executing conversation: \"${request.query}\"")

        val controlRouter = com.alone.control.ControlStoneRouter()
        if (controlRouter.isControlRequest(request.query)) {
            val task = controlRouter.routeToTask(request.query)
            if (task != null) {
                val app = try { com.alone.AloneApplication.instance } catch (e: Exception) { null }
                if (app != null) {
                    val controlStone = com.alone.control.ControlStone.getInstance(app)
                    val result = controlStone.executeTask(task)
                    val responseText = if (result.success) {
                        (result.data as? Map<*, *>)?.get("message") as? String
                            ?: "Playing a ${task.parameters["query"]} video on YouTube."
                    } else {
                        result.error ?: "I couldn't complete the control task on YouTube."
                    }
                    return AgentResponse(
                        text = responseText,
                        isError = !result.success,
                        toolResult = result
                    )
                }
            }
        }

        val loop = agentLoop
        if (loop != null) {
            Log.i(TAG, "Delegating task to AloneAgentLoop")
            val loopResult = loop.run(request.query, context)
            return when (loopResult) {
                is com.alone.brain.agent.AgentLoopResult.Success -> AgentResponse(
                    text = loopResult.spokenText,
                    toolResult = loopResult.assistantResult
                )
                is com.alone.brain.agent.AgentLoopResult.RequiresConfirmation -> AgentResponse(
                    text = loopResult.prompt,
                    requiresConfirmation = true,
                    toolResult = loopResult.pendingAction
                )
                is com.alone.brain.agent.AgentLoopResult.Error -> AgentResponse(
                    text = loopResult.message,
                    isError = true
                )
            }
        }

        val answer = stoneClient.answerQuestion(request.query)
        return AgentResponse(
            text = answer.summary + "\n\n" + answer.items.joinToString("\n") { "• ${it.title} ${it.subtitle.orEmpty()}" },
            toolResult = answer
        )
    }

    private fun isMultiStepTask(query: String): Boolean {
        val lower = query.lowercase()
        return lower.contains(" and ") ||
                lower.contains(" then ") ||
                lower.contains("after that") ||
                lower.contains("search for") && lower.contains("open") ||
                lower.contains("play") && lower.contains("youtube")
    }
}

/**
 * Fake implementation of Brain for deterministic unit tests.
 */
class FakeStoneBrain(
    var cannedPlan: AgentPlan = AgentPlan(
        isAllowed = true,
        steps = listOf("Open YouTube", "Search Telugu movies"),
        targetIntent = "OPEN_APP",
        targetParameter = "youtube"
    ),
    var cannedResponse: AgentResponse = AgentResponse(text = "Opening YouTube now.")
) : Brain {
    var lastUnderstoodRequest: UserRequest? = null
    var lastConversationRequest: UserRequest? = null

    override suspend fun understand(request: UserRequest, context: AssistantContext): AgentPlan {
        lastUnderstoodRequest = request
        return cannedPlan
    }

    override suspend fun executeConversation(request: UserRequest, context: AssistantContext): AgentResponse {
        lastConversationRequest = request
        return cannedResponse
    }
}

// Backward-compatibility aliases
typealias AloneMistralBrain = AloneStoneBrain
typealias FakeMistralBrain = FakeStoneBrain
