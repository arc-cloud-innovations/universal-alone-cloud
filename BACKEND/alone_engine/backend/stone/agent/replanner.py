"""
Stone 5.0 - Agent Replanner Engine
==================================
Dynamically updates and repairs plans when observations deviate from expectations (Sections 10 & 14).
"""

from typing import List, Optional
import uuid
from backend.stone.agent.schemas import AgentStep, ActionRisk
from backend.stone.agent.state import AgentState


class AgentReplanner:
    """Modifies the plan based on failure diagnostics or new screen state."""

    @classmethod
    async def replan_on_failure(cls, failed_step: AgentStep, state: AgentState) -> bool:
        """Adapts the remaining plan with an alternative recovery step."""
        state.replans += 1
        state.add_event(
            "agent.replanning",
            f"Replanning around failed step '{failed_step.description}'",
            {"failed_action": failed_step.action, "replans_count": state.replans}
        )

        # Generate an alternative fallback step
        alt_step = None
        if failed_step.action == "android.open_app":
            # Alternative: try opening via search intent or web view
            app_name = failed_step.arguments.get("app_name", "")
            alt_step = AgentStep(
                id=f"step_{uuid.uuid4().hex[:6]}",
                description=f"Launch {app_name} via search intent fallback",
                action="android.search",
                arguments={"query": app_name, "app_name": app_name},
                expected_observation=f"App launched via fallback: {app_name}",
                risk_level=ActionRisk.LOW_RISK.value
            )
        elif failed_step.action == "vision.ground":
            # Alternative: re-inspect screen first
            alt_step = AgentStep(
                id=f"step_{uuid.uuid4().hex[:6]}",
                description="Re-inspect screen hierarchy to re-ground target",
                action="android.inspect_screen",
                arguments={"question": "Find actionable buttons"},
                expected_observation="Updated screen hierarchy",
                risk_level=ActionRisk.READ_ONLY.value
            )

        if alt_step:
            # Insert alternative step before remaining steps
            state.plan.insert(state.current_step_index, alt_step)
            return True

        return False
