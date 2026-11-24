"""
Action Planner for CONTROL STONE 1.0.
Deconstructs commands into deterministic OPEN -> FIND -> ACT -> OBSERVE -> VERIFY sequences.
"""

from typing import List, Dict, Any, Optional
from brain.schemas.control.models import StoneActionRequest, AndroidActionStep, ActionType


class ActionPlanner:
    """Creates verified step-by-step action plans for Android device control."""

    def refine_plan(self, request: StoneActionRequest) -> List[AndroidActionStep]:
        refined_steps = []

        for step in request.actions:
            if step.action == ActionType.LAUNCH_APP:
                refined_steps.append(step)
                # Follow launch with observation and verification step
                refined_steps.append(
                    AndroidActionStep(
                        action=ActionType.OBSERVE_SCREEN,
                        expected_state=f"package_visible_{step.target}"
                    )
                )
            elif step.action == ActionType.TYPE_TEXT:
                refined_steps.append(step)
                refined_steps.append(
                    AndroidActionStep(
                        action=ActionType.OBSERVE_SCREEN,
                        expected_state="input_reflected"
                    )
                )
            else:
                refined_steps.append(step)

        return refined_steps
