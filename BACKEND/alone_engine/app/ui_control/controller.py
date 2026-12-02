"""
ALONE Dynamic UI Control Engine - Central Controller
Orchestrates UI observation, dynamic action planning, execution, verification, and recovery
via the Universal UI Agent.
"""

from typing import Dict, Any, Optional
from app.ui_control.context import UIContext
from app.utils.logger import get_logger

logger = get_logger("ui_control.controller")


class DynamicUIControlEngine:
    """Central façade for the Dynamic UI Control Engine delegating to UniversalUIAgent."""

    def __init__(self):
        from app.agents.universal_ui_agent import UniversalUIAgent
        self.agent = UniversalUIAgent()

    @property
    def context(self) -> UIContext:
        return self.agent.context

    def handle_request(self, user_command: str) -> Dict[str, Any]:
        """Executes a user request dynamically through the Universal UI Agent."""
        return self.agent.run_task(user_command)

    def cancel(self) -> None:
        """Stops active execution immediately."""
        self.agent.cancel()
