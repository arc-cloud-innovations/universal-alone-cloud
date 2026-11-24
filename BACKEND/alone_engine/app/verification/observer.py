import time
from typing import Dict, Any, Optional
from app.agents.base_agent import BaseAgent
from app.system.system_context import SystemContext
from app.utils.logger import get_logger

logger = get_logger("verification.observer")


class StateSnapshot:
    """Captures relevant OS state before and after an action."""

    def __init__(self, timestamp: float, running_apps: list, cpu_usage: float, memory_usage: float):
        self.timestamp = timestamp
        self.running_apps = running_apps
        self.cpu_usage = cpu_usage
        self.memory_usage = memory_usage


class Observer:
    """Observes the host system environment to capture state deltas."""

    def __init__(self, agent: BaseAgent):
        self.agent = agent

    def capture_snapshot(self) -> StateSnapshot:
        """Takes a lightweight snapshot of running apps and system metrics."""
        ctx = self.agent.get_system_context()
        return StateSnapshot(
            timestamp=time.time(),
            running_apps=list(ctx.applications.running),
            cpu_usage=ctx.cpu.usage_percent,
            memory_usage=ctx.memory.usage_percent
        )
