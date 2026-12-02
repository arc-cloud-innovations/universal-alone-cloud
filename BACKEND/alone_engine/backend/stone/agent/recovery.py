"""
Stone 5.0 - Agent Self-Correction & Recovery Engine
===================================================
Orchestrates retries, alternative steps, replanning, and user escalation (Sections 14, 15, 41).
"""

from typing import Tuple
from backend.stone.agent.schemas import AgentStep, AgentStatus
from backend.stone.agent.state import AgentState
from backend.stone.agent.replanner import AgentReplanner


class AgentRecoveryEngine:
    """Manages failure recovery policies."""

    @classmethod
    async def handle_failure(cls, failed_step: AgentStep, state: AgentState) -> Tuple[bool, str]:
        """
        Executes bounded recovery strategies:
        1. Retry step if below max retries
        2. Replan with alternative action if replan quota available
        3. Terminate with truthful failure report
        """
        state.status = AgentStatus.RECOVERING

        # Strategy 1: Step Retry
        if failed_step.retries < 2:
            failed_step.retries += 1
            state.retries += 1
            state.add_event(
                "agent.recovering",
                f"Retrying step '{failed_step.description}' (attempt {failed_step.retries + 1}/3)",
                {"step_id": failed_step.id, "retries": failed_step.retries}
            )
            return True, f"Retrying step '{failed_step.description}'."

        # Strategy 2: Dynamic Replanning
        if state.replans < 3:
            replanned = await AgentReplanner.replan_on_failure(failed_step, state)
            if replanned:
                state.status = AgentStatus.EXECUTING
                return True, "Replanned with alternative recovery step."

        # Strategy 3: Exhausted Recovery
        state.failed_steps.append(failed_step)
        state.status = AgentStatus.FAILED
        state.final_answer = f"I couldn't complete the task because '{failed_step.description}' failed verification after {failed_step.retries} retries."
        state.add_event("agent.failed", state.final_answer)
        return False, state.final_answer
