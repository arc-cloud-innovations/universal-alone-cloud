package com.alone.brain

import kotlinx.coroutines.flow.Flow

/**
 * Interface for AI Brain implementations that support real-time token streaming.
 */
interface StreamingBrain {
    /**
     * Stream response tokens in real-time as they are emitted by the model provider.
     */
    fun streamResponse(
        request: UserRequest,
        context: AssistantContext
    ): Flow<String>
}
