package com.alone

import com.alone.actions.ActionRegistry
import com.alone.assistant.AssistantSession
import com.alone.brain.CommandPlanner
import com.alone.brain.StructuredIntent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandPlannerTest {

    private val registry = ActionRegistry()
    private val planner = CommandPlanner(registry)

    @Test
    fun testPlannerAllowsRegisteredActionWhenUnlocked() {
        val intent = StructuredIntent(intent = "OPEN_APPLICATION", target = "YouTube")
        val session = AssistantSession(isDeviceLocked = false)
        val plan = planner.plan(intent, session)
        assertTrue(plan.isAllowed)
    }

    @Test
    fun testPlannerBlocksAppOpenWhenDeviceLocked() {
        val intent = StructuredIntent(intent = "OPEN_APPLICATION", target = "YouTube")
        val session = AssistantSession(isDeviceLocked = true)
        val plan = planner.plan(intent, session)
        assertFalse(plan.isAllowed)
        assertTrue(plan.reason.contains("unlock"))
    }

    @Test
    fun testPlannerAllowsSystemInfoWhenDeviceLocked() {
        val intent = StructuredIntent(intent = "SYSTEM_INFO")
        val session = AssistantSession(isDeviceLocked = true)
        val plan = planner.plan(intent, session)
        assertTrue(plan.isAllowed)
    }

    @Test
    fun testPlannerRejectsUnknownIntent() {
        val intent = StructuredIntent(intent = "UNKNOWN")
        val session = AssistantSession(isDeviceLocked = false)
        val plan = planner.plan(intent, session)
        assertFalse(plan.isAllowed)
    }
}
