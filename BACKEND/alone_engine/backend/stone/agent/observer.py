"""
Stone 5.0 - Agent Observation Engine
====================================
Transforms execution outputs and live device signals into verified evidence (Section 12).
"""

from typing import Dict, Any
from datetime import datetime, timezone
from backend.stone.agent.schemas import AgentStep, AgentObservation
from backend.stone.agent.state import AgentState


class AgentObserver:
    """Captures and structures observations resulting from executed actions."""

    @classmethod
    async def observe(cls, step: AgentStep, execution_result: Dict[str, Any], state: AgentState) -> AgentObservation:
        """Constructs an observation from the step execution."""
        obs_type = "tool_result"
        if step.action.startswith("vision.") or "screen" in step.action:
            obs_type = "screen_observation"
        elif not execution_result.get("success", False):
            obs_type = "error"

        obs = AgentObservation(
            step_id=step.id,
            observation_type=obs_type,
            data=execution_result,
            timestamp=datetime.now(timezone.utc)
        )
        state.observations.append(obs)
        return obs
