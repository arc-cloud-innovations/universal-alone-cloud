from typing import Optional, Any, TYPE_CHECKING
from app.system.system_context import SystemContext
from app.utils.logger import get_logger

if TYPE_CHECKING:
    from app.agents.base_agent import BaseAgent

logger = get_logger("system_scanner")


class SystemScanner:
    """Decoupled scanner that delegates system telemetry to the registered device agent."""

    def __init__(self, agent: Any):
        self.agent = agent

    def scan(self) -> SystemContext:
        """Collects the system context snapshot from the device agent."""
        logger.debug(f"Scanning system via {self.agent.platform_name} agent...")
        return self.agent.get_system_context()
