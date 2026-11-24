"""
Stone 5.0 - Confirmation Manager
=================================
Manages pending user confirmations for high-risk actions (Section 20).
"""

from typing import Dict, Any, Optional, Tuple
from backend.stone.agent.state import AgentState
from backend.stone.agent.schemas import AgentStatus, AgentStep


class ConfirmationManager:
    """Handles requests for user confirmation and state transitions."""

    @classmethod
    def request_confirmation(cls, state: AgentState, step: AgentStep, reason: str) -> None:
        """Transitions task state to WAITING_CONFIRMATION."""
        state.status = AgentStatus.WAITING_CONFIRMATION
        state.waiting_confirmation = True
        state.confirmation_prompt = f"Action '{step.description}' requires confirmation: {reason}"
        state.add_event(
            "agent.waiting_confirmation",
            state.confirmation_prompt,
            {"step_id": step.id, "action": step.action, "risk": step.risk_level}
        )

    @classmethod
    def apply_confirmation(cls, state: AgentState, confirmed: bool, feedback: Optional[str] = None) -> Tuple[bool, str]:
        """Applies user's confirmation decision."""
        if not state.waiting_confirmation:
            return False, "Task is not waiting for confirmation."

        state.waiting_confirmation = False
        state.confirmation_prompt = None

        if confirmed:
            state.status = AgentStatus.EXECUTING
            state.add_event("agent.confirmed", "User approved the action.", {"feedback": feedback})
            return True, "Action approved by user."
        else:
            state.status = AgentStatus.CANCELLED
            state.final_answer = f"Task cancelled by user: {feedback or 'User declined confirmation.'}"
            state.add_event("agent.cancelled", state.final_answer)
            return False, "Action rejected by user."
