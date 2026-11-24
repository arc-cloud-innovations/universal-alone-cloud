package com.alone.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentIntelligenceTest {

    @Test
    fun testAgentTaskCreationAndStatus() {
        val task = AgentTask(
            goal = "Open YouTube and search for Telugu movies",
            autonomyLevel = AgentAutonomyLevel.LEVEL_4
        )

        assertNotNull(task.taskId)
        assertEquals(AgentTaskStatus.CREATED, task.status)
        assertEquals(AgentAutonomyLevel.LEVEL_4, task.autonomyLevel)
        assertEquals("Open YouTube and search for Telugu movies", task.goal)
        assertFalse(task.waitingConfirmation)
    }

    @Test
    fun testAgentAutonomyLevelsAndPermissions() {
        val permManager = AgentPermissionManager()

        // Level 0: Chat only blocks any tool execution
        assertFalse(permManager.canExecuteAction("android.open_app", isHighRisk = false, AgentAutonomyLevel.LEVEL_0))

        // Level 4: Safe actions allowed, high-risk actions require confirmation
        assertTrue(permManager.canExecuteAction("android.open_app", isHighRisk = false, AgentAutonomyLevel.LEVEL_4))
        assertFalse(permManager.canExecuteAction("android.delete_data", isHighRisk = true, AgentAutonomyLevel.LEVEL_4))
    }

    @Test
    fun testAgentStateModel() {
        val state = AgentState(
            taskId = "task_test123",
            goal = "Evaluate 20% of 500",
            status = AgentTaskStatus.COMPLETED,
            currentStepIndex = 1,
            totalSteps = 1,
            lastObservation = "Calculation result 100 verified",
            isWaitingConfirmation = false
        )

        assertEquals("task_test123", state.taskId)
        assertEquals(AgentTaskStatus.COMPLETED, state.status)
        assertEquals(1, state.currentStepIndex)
        assertEquals("Calculation result 100 verified", state.lastObservation)
    }
}
