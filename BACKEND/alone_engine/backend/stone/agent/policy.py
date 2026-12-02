"""
Stone 5.0 - Agent Policy & Autonomy Engine
==========================================
Enforces Autonomy Levels 0 to 5 and maps action risks against user authorizations (Sections 3, 21, 39, 40).
"""

from typing import Tuple, Dict, Any, Optional
from backend.stone.agent.schemas import AutonomyLevel, ActionRisk, AgentStep
from backend.stone.agent.state import AgentState


class AgentPolicyEngine:
    """Evaluates whether an action is allowed, blocked, or requires confirmation."""

    @classmethod
    def evaluate_step(cls, step: AgentStep, state: AgentState) -> Tuple[bool, bool, str]:
        """
        Evaluates step against active autonomy level and risk.
        Returns:
            (allowed: bool, requires_confirmation: bool, reason: str)
        """
        level = state.autonomy_level
        risk = step.risk_level

        # LEVEL 0: Chat only
        if level == AutonomyLevel.LEVEL_0:
            return False, False, "Action prohibited: autonomy level is set to Chat Only (Level 0)."

        # LEVEL 1: Suggest actions only
        if level == AutonomyLevel.LEVEL_1:
            return False, True, "Autonomy Level 1: Action suggested but requires explicit confirmation."

        # LEVEL 2: Safe read-only actions only
        if level == AutonomyLevel.LEVEL_2:
            if risk == ActionRisk.READ_ONLY.value:
                return True, False, "Read-only action allowed at Level 2."
            return False, False, f"Action blocked: risk tier '{risk}' is not permitted at Level 2 (Read-only)."

        # LEVEL 3: Reversible actions
        if level == AutonomyLevel.LEVEL_3:
            if risk in [ActionRisk.READ_ONLY.value, ActionRisk.LOW_RISK.value, ActionRisk.REVERSIBLE.value]:
                return True, False, "Reversible action allowed at Level 3."
            return False, False, f"Action blocked: risk tier '{risk}' is not permitted at Level 3."

        # LEVEL 4: Multi-step autonomous execution (Default)
        if level == AutonomyLevel.LEVEL_4:
            if risk in [ActionRisk.HIGH_IMPACT.value, ActionRisk.IRREVERSIBLE.value, ActionRisk.SENSITIVE.value]:
                return True, True, "High-impact action requires explicit user confirmation before proceeding."
            return True, False, "Standard multi-step action approved."

        # LEVEL 5: Extended workflows
        if level == AutonomyLevel.LEVEL_5:
            if risk == ActionRisk.IRREVERSIBLE.value:
                return True, True, "Irreversible action requires explicit confirmation."
            return True, False, "Extended workflow action approved."

        return True, False, "Action permitted."
