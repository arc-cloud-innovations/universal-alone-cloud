package com.alone.control.agents

import android.util.Log

class AgentRegistry {
    private val agents = mutableMapOf<String, ControlAgent>()

    fun registerAgent(agent: ControlAgent) {
        agents[agent.name.lowercase()] = agent
        Log.d("AgentRegistry", "Registered agent: ${agent.name} v${agent.version}")
    }

    fun unregisterAgent(agentName: String) {
        agents.remove(agentName.lowercase())
    }

    fun findAgent(name: String): ControlAgent? {
        return agents[name.lowercase()]
    }

    fun listAgents(): List<ControlAgent> {
        return agents.values.toList()
    }

    fun clear() {
        agents.clear()
    }
}
