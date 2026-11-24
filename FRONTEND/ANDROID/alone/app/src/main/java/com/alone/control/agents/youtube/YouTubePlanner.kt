package com.alone.control.agents.youtube

import com.alone.control.ControlTask
import com.alone.control.planner.Action
import com.alone.control.planner.ActionPlan
import com.alone.control.planner.ActionType

class YouTubePlanner {

    companion object {
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"
    }

    fun createPlan(task: ControlTask): ActionPlan {
        val query: String = task.getStringParam("query", "AI Introduction")
        val selection: String = task.getStringParam("selection", "any")

        val actions = listOf(
            Action(
                id = "1",
                type = ActionType.OPEN_APPLICATION,
                target = YOUTUBE_PACKAGE,
                parameters = emptyMap(),
                timeoutMs = 10000L
            ),
            Action(
                id = "2",
                type = ActionType.WAIT_FOR_ELEMENT,
                target = "search",
                parameters = emptyMap(),
                timeoutMs = 8000L
            ),
            Action(
                id = "3",
                type = ActionType.CLICK_ELEMENT,
                target = "search",
                parameters = emptyMap(),
                timeoutMs = 5000L
            ),
            Action(
                id = "4",
                type = ActionType.INPUT_TEXT,
                target = "search_field",
                parameters = mapOf("text" to query),
                timeoutMs = 5000L
            ),
            Action(
                id = "5",
                type = ActionType.SUBMIT_SEARCH,
                target = "submit",
                parameters = mapOf("query" to query),
                timeoutMs = 5000L
            ),
            Action(
                id = "6",
                type = ActionType.OBSERVE,
                target = "results",
                parameters = emptyMap(),
                timeoutMs = 12000L
            ),
            Action(
                id = "7",
                type = ActionType.SELECT_RESULT,
                target = "video_result",
                parameters = mapOf("selection" to selection),
                timeoutMs = 8000L
            ),
            Action(
                id = "8",
                type = ActionType.VERIFY_PLAYBACK,
                target = "player",
                parameters = emptyMap(),
                timeoutMs = 15000L
            )
        )

        return ActionPlan(
            taskId = task.taskId,
            actions = actions
        )
    }
}
