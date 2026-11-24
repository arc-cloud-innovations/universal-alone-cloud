package com.alone.control.agents

import com.alone.control.ControlTask

class AgentSelector(
    private val registry: AgentRegistry
) {
    fun selectAgent(task: ControlTask): ControlAgent? {
        val agents = registry.listAgents()
        for (agent in agents) {
            if (agent.canHandle(task)) {
                return agent
            }
        }
        return null
    }
}
