package com.alone.brain

import kotlinx.coroutines.flow.Flow

/**
 * Default Brain Gateway coordinator for ALONE.
 * Manages provider resolution between remote model router and local on-device rules.
 */
class DefaultBrainGateway(
    val localBrain: LocalBrain = LocalBrain(),
    val remoteGateway: RemoteBrainGateway? = RemoteBrainGateway(localFallbackBrain = localBrain),
    var preferLocal: Boolean = false
) : BrainGateway, StreamingBrain {

    override suspend fun healthCheck(): BrainHealth {
        if (preferLocal || remoteGateway == null) {
            return localBrain.healthCheck()
        }
        val remoteHealth = remoteGateway.healthCheck()
        return if (remoteHealth.healthy) {
            remoteHealth
        } else {
            localBrain.healthCheck()
        }
    }

    override suspend fun understand(
        request: UserRequest,
        context: AssistantContext
    ): AgentPlan {
        if (preferLocal || remoteGateway == null) {
            return localBrain.understand(request, context)
        }
        return remoteGateway.understand(request, context)
    }

    override suspend fun executeConversation(
        request: UserRequest,
        context: AssistantContext
    ): AgentResponse {
        if (preferLocal || remoteGateway == null) {
            return localBrain.executeConversation(request, context)
        }
        return remoteGateway.executeConversation(request, context)
    }

    override fun streamResponse(
        request: UserRequest,
        context: AssistantContext
    ): Flow<String> {
        if (preferLocal || remoteGateway == null) {
            return localBrain.streamResponse(request, context)
        }
        return remoteGateway.streamResponse(request, context)
    }

    override fun stream(
        prompt: String,
        model: String,
        context: AssistantContext
    ): Flow<String> {
        if (preferLocal || remoteGateway == null) {
            return localBrain.streamResponse(UserRequest(prompt), context)
        }
        return remoteGateway.stream(prompt, model, context)
    }

    override suspend fun moderate(text: String): Boolean {
        if (preferLocal || remoteGateway == null) return true
        return remoteGateway.moderate(text)
    }

    override suspend fun embed(text: String, isCode: Boolean): List<Float> {
        if (preferLocal || remoteGateway == null) return emptyList()
        return remoteGateway.embed(text, isCode)
    }
}
