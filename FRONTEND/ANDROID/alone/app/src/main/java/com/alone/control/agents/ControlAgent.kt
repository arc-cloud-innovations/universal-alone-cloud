package com.alone.control.agents

import com.alone.control.ControlTask
import com.alone.control.execution.ExecutionContext
import com.alone.control.execution.ExecutionResult
import com.alone.control.planner.ActionPlan

/**
 * Core interface for all specialized Android Control Agents.
 */
interface ControlAgent {
    val name: String
    val version: String
    val supportedDomain: String

    fun canHandle(task: ControlTask): Boolean

    suspend fun plan(task: ControlTask): ActionPlan

    suspend fun execute(
        plan: ActionPlan,
        context: ExecutionContext
    ): ExecutionResult
}
