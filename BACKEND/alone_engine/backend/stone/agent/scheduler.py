"""
Stone 5.0 - Step Scheduler
==========================
Schedules and selects the next actionable step in an AgentState plan (Section 9).
"""

from typing import Optional, Set
from backend.stone.agent.schemas import AgentStep
from backend.stone.agent.state import AgentState
from backend.stone.agent.dependencies import DependencyResolver


class StepScheduler:
    """Selects the next ready step based on dependency resolution."""

    @classmethod
    def get_next_step(cls, state: AgentState) -> Optional[AgentStep]:
        """Returns the next pending step whose dependencies are satisfied."""
        if not state.plan or state.current_step_index >= len(state.plan):
            return None

        completed_ids = {s.id for s in state.completed_steps}

        for idx in range(state.current_step_index, len(state.plan)):
            step = state.plan[idx]
            if step.status == "pending" and DependencyResolver.are_dependencies_met(step, completed_ids):
                state.current_step_index = idx
                return step

        return None
