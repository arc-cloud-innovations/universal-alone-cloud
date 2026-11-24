package com.alone.agent

import com.alone.naturallanguage.ActionPlanner
import com.alone.naturallanguage.models.ActionPlan
import com.alone.naturallanguage.models.ConversationContext
import com.alone.naturallanguage.models.UserIntent
import com.alone.voice.VoiceLogger

/**
 * High-level agent task planner.
 */
class Planner(
    private val actionPlanner: ActionPlanner
) {

    suspend fun createPlan(intent: UserIntent, context: ConversationContext): ActionPlan {
        VoiceLogger.agent("Planner: Decomposing intent \"${intent.category}\" into action steps")
        return actionPlanner.createPlan(intent, context)
    }
}
