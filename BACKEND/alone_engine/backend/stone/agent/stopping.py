"""
Stone 5.0 - Agent Stopping Controller
=====================================
Determines when the autonomous execution loop must terminate (Section 16).
Prevents infinite loops and guarantees orderly task finalization.
"""

from typing import Tuple
from backend.stone.agent.state import AgentState
from backend.stone.agent.schemas import AgentStatus
from backend.stone.agent.budgets import BudgetController


class StoppingController:
    """Controls loop termination conditions."""

    def __init__(self, budget_controller: BudgetController):
        self.budget_controller = budget_controller

    def should_stop(self, state: AgentState) -> Tuple[bool, str]:
        """
        Evaluates whether the agent loop should stop.
        Returns:
            (should_stop: bool, reason: str)
        """
        # 1. Terminal statuses
        if state.status == AgentStatus.COMPLETED:
            return True, "Goal completed successfully."
        if state.status == AgentStatus.CANCELLED:
            return True, "Task cancelled."
        if state.status == AgentStatus.FAILED:
            return True, "Task failed."
        if state.status == AgentStatus.WAITING_CONFIRMATION:
            return True, "Paused: waiting for user confirmation."
        if state.status == AgentStatus.PAUSED:
            return True, "Task paused by user."

        # 2. Ambiguity unresolved
        if state.objective.is_ambiguous:
            state.status = AgentStatus.WAITING_CONFIRMATION
            return True, f"Goal is ambiguous: {state.objective.ambiguity_reason}"

        # 3. Budget & Resource Limits
        within_budget, budget_reason = self.budget_controller.check_budget(state)
        if not within_budget:
            state.status = AgentStatus.FAILED
            state.final_answer = f"Task aborted: {budget_reason}"
            return True, budget_reason

        # 4. All steps completed check
        if state.plan and state.current_step_index >= len(state.plan):
            state.status = AgentStatus.COMPLETED
            return True, "All planned steps completed."

        return False, "Continue execution."
