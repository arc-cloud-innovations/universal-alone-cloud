package com.alone.control

import android.graphics.Rect
import com.alone.control.agents.AgentRegistry
import com.alone.control.agents.AgentSelector
import com.alone.control.agents.ControlAgent
import com.alone.control.execution.ExecutionContext
import com.alone.control.execution.ExecutionResult
import com.alone.control.observation.UIElement
import com.alone.control.observation.UIState
import com.alone.control.planner.Action
import com.alone.control.planner.ActionPlan
import com.alone.control.planner.ActionType
import com.alone.control.recovery.FailureReason
import com.alone.control.recovery.RecoveryManager
import com.alone.control.recovery.RecoveryStrategy
import com.alone.control.recovery.RetryPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlStoneCoreTest {

    private class FakeAgent(
        override val name: String = "TestAgent",
        override val version: String = "1.0",
        override val supportedDomain: String = "application_control"
    ) : ControlAgent {
        override fun canHandle(task: ControlTask): Boolean {
            return task.application.name.equals("TestApp", ignoreCase = true)
        }

        override suspend fun plan(task: ControlTask): ActionPlan {
            return ActionPlan(
                taskId = task.taskId,
                actions = listOf(
                    Action(id = "1", type = ActionType.OPEN_APPLICATION, target = "com.test.app")
                )
            )
        }

        override suspend fun execute(plan: ActionPlan, context: ExecutionContext): ExecutionResult {
            return ExecutionResult(
                success = true,
                action = "TEST",
                target = "test",
                observed = true,
                verified = true
            )
        }
    }

    @Test
    fun testAgentRegistryAndSelector() {
        val registry = AgentRegistry()
        val agent = FakeAgent()
        registry.registerAgent(agent)

        assertEquals(1, registry.listAgents().size)
        assertNotNull(registry.findAgent("TestAgent"))

        val selector = AgentSelector(registry)
        val validTask = ControlTask(
            taskId = "1",
            domain = "application_control",
            application = AppTarget("TestApp", "com.test.app"),
            intent = "open"
        )
        val selected = selector.selectAgent(validTask)
        assertNotNull(selected)
        assertEquals("TestAgent", selected!!.name)

        val invalidTask = ControlTask(
            taskId = "2",
            domain = "application_control",
            application = AppTarget("UnknownApp", "com.unknown.app"),
            intent = "open"
        )
        assertNull(selector.selectAgent(invalidTask))
    }

    @Test
    fun testRecoveryManagerStrategies() {
        val policy = RetryPolicy(maxRetries = 2)
        val recovery = RecoveryManager(policy)

        val actionId = "action_1"
        assertTrue(recovery.canRetry(actionId))
        assertEquals(0, recovery.getRetryCount(actionId))

        // Attempt 1
        recovery.recordAttempt(actionId)
        assertTrue(recovery.canRetry(actionId))

        val strat1 = recovery.determineStrategy(actionId, FailureReason.ELEMENT_NOT_FOUND, 0)
        assertEquals(RecoveryStrategy.WAIT, strat1)

        val strat2 = recovery.determineStrategy(actionId, FailureReason.ELEMENT_NOT_FOUND, 1)
        assertEquals(RecoveryStrategy.REOBSERVE, strat2)

        // Attempt 2
        recovery.recordAttempt(actionId)
        assertFalse(recovery.canRetry(actionId))

        // Max retries reached
        val stratMax = recovery.determineStrategy(actionId, FailureReason.SEARCH_INPUT_NOT_FOUND, 2)
        assertEquals(RecoveryStrategy.BACK, stratMax)
    }

    @Test
    fun testUIStateSemanticSearch() {
        val elements = listOf(
            UIElement(
                id = "com.google.android.youtube:id/menu_item_search",
                text = null,
                contentDescription = "Search",
                className = "android.widget.ImageView",
                packageName = "com.google.android.youtube",
                clickable = true,
                editable = false,
                enabled = true,
                selected = false,
                bounds = Rect(900, 100, 1000, 200)
            ),
            UIElement(
                id = "com.google.android.youtube:id/search_edit_text",
                text = "Search YouTube",
                contentDescription = null,
                className = "android.widget.EditText",
                packageName = "com.google.android.youtube",
                clickable = true,
                editable = true,
                enabled = true,
                selected = false,
                bounds = Rect(100, 100, 900, 200)
            )
        )

        val state = UIState(
            packageName = "com.google.android.youtube",
            activityName = "com.google.android.apps.youtube.app.WatchWhileActivity",
            elements = elements,
            timestamp = System.currentTimeMillis()
        )

        val searchBtn = state.findElementByDescription("Search")
        assertNotNull(searchBtn)
        assertEquals("com.google.android.youtube:id/menu_item_search", searchBtn!!.id)

        val searchInput = state.findElementById("search_edit_text")
        assertNotNull(searchInput)
        assertTrue(searchInput!!.editable)

        val semanticMatch = state.findElementBySemantic("Search")
        assertNotNull(semanticMatch)
    }
}
