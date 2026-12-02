"""
Stone 5.0 - Agent Execution Budget Controller
=============================================
Enforces execution budgets to prevent runaway loops or excessive resource consumption (Sections 22 & 42).
"""

import time
from typing import Tuple, Optional
from datetime import datetime, timezone
from backend.stone.agent.state import AgentState


class BudgetController:
    """Monitors and enforces execution boundaries."""

    def __init__(
        self,
        max_steps: int = 30,
        max_tool_calls: int = 30,
        max_retries_per_step: int = 2,
        max_replans: int = 5,
        max_execution_time_seconds: float = 300.0,
        max_vision_calls: int = 15
    ):
        self.max_steps = max_steps
        self.max_tool_calls = max_tool_calls
        self.max_retries_per_step = max_retries_per_step
        self.max_replans = max_replans
        self.max_execution_time_seconds = max_execution_time_seconds
        self.max_vision_calls = max_vision_calls

    def check_budget(self, state: AgentState) -> Tuple[bool, str]:
        """Checks if any budget or resource limit has been exceeded."""
        # 1. Total steps check
        total_executed = len(state.completed_steps) + len(state.failed_steps)
        if total_executed >= self.max_steps:
            return False, f"Budget exceeded: maximum steps limit ({self.max_steps}) reached."

        # 2. Tool calls check
        if len(state.tool_results) >= self.max_tool_calls:
            return False, f"Budget exceeded: maximum tool calls ({self.max_tool_calls}) reached."

        # 3. Replans check
        if state.replans >= self.max_replans:
            return False, f"Budget exceeded: maximum replan attempts ({self.max_replans}) reached."

        # 4. Execution time check
        elapsed = (datetime.now(timezone.utc) - state.started_at).total_seconds()
        if elapsed >= self.max_execution_time_seconds:
            return False, f"Budget exceeded: execution time limit ({self.max_execution_time_seconds}s) reached."

        return True, "Within budget boundaries."
