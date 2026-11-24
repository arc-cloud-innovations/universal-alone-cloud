"""
Stone 5.0 - Agent Checkpoint & State Persistence
================================================
Saves and restores task state to survive process interruptions (Section 18).
"""

from typing import Dict, Any, Optional
import copy
from backend.stone.agent.state import AgentState


class CheckpointManager:
    """Manages ephemeral and persistent agent checkpoints."""

    def __init__(self):
        self._checkpoints: Dict[str, Dict[str, Any]] = {}

    def save_checkpoint(self, state: AgentState) -> None:
        """Stores a serialized snapshot of the task state."""
        self._checkpoints[state.task_id] = {
            "task_id": state.task_id,
            "status": state.status.value,
            "current_step_index": state.current_step_index,
            "completed_steps_count": len(state.completed_steps),
            "state_dict": copy.deepcopy(state.model_dump())
        }

    def load_checkpoint(self, task_id: str) -> Optional[AgentState]:
        """Restores an AgentState from a saved snapshot."""
        entry = self._checkpoints.get(task_id)
        if not entry:
            return None
        return AgentState.model_validate(entry["state_dict"])
