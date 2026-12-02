"""
Stone 5.0 - Agent Objective & Ambiguity Engine
==============================================
Parses and validates user goals into structured objectives (Sections 6, 7, 8).
Detects ambiguous pronouns, unresolved entities, and defines clear success conditions.
"""

import re
from typing import List, Dict, Any, Optional, Tuple
from pydantic import BaseModel, Field
from backend.stone.agent.schemas import ActionRisk


class AgentObjective(BaseModel):
    """Structured representation of the user's authorized goal (Section 6)."""
    goal: str
    success_conditions: List[str] = Field(default_factory=list)
    constraints: List[str] = Field(default_factory=list)
    user_authorization: Dict[str, Any] = Field(default_factory=dict)
    risk_level: str = ActionRisk.LOW_RISK.value
    required_capabilities: List[str] = Field(default_factory=list)
    is_ambiguous: bool = False
    ambiguity_reason: Optional[str] = None


class ObjectiveEngine:
    """Parses raw user prompts and evaluates ambiguity."""

    VAGUE_PRONOUNS = ["it", "them", "that", "this", "this message", "this thing", "him", "her", "these"]

    @classmethod
    def analyze(cls, prompt: str, context: Optional[Dict[str, Any]] = None) -> AgentObjective:
        """Parses user prompt into a concrete AgentObjective."""
        p_clean = (prompt or "").strip()
        p_lower = p_clean.lower()

        # 1. Ambiguity Detection (Section 8)
        # E.g. "Send it to John" where "it" is not in context
        is_ambiguous = False
        ambiguity_reason = None

        if any(re.search(r"\b" + p + r"\b", p_lower) for p in cls.VAGUE_PRONOUNS):
            has_prior_ref = bool(context and (context.get("last_topic") or context.get("active_file") or context.get("selected_text")))
            if not has_prior_ref and ("send" in p_lower or "delete" in p_lower or "share" in p_lower):
                is_ambiguous = True
                ambiguity_reason = f"The reference '{p_clean}' contains ambiguous pronouns without active context."

        # 2. Extract capabilities needed
        capabilities = []
        if any(kw in p_lower for kw in ["youtube", "app", "open", "settings", "whatsapp", "chrome", "battery", "phone"]):
            capabilities.append("android")
        if any(kw in p_lower for kw in ["screen", "button", "tap", "click", "look", "see", "read", "first result"]):
            capabilities.append("vision")
        if any(kw in p_lower for kw in ["research", "who is", "strategy", "history", "search web", "find info"]):
            capabilities.append("research")
        if any(kw in p_lower for kw in ["calculate", "math", "percent", "20%"]):
            capabilities.append("calculator")
        if any(kw in p_lower for kw in ["remember", "profile", "project", "my preference"]):
            capabilities.append("memory")

        # 3. Assess risk level
        risk = ActionRisk.LOW_RISK.value
        if any(kw in p_lower for kw in ["delete", "remove", "erase", "format", "pay", "buy", "transfer"]):
            risk = ActionRisk.HIGH_IMPACT.value
        elif any(kw in p_lower for kw in ["send message", "email", "post"]):
            risk = ActionRisk.SIDE_EFFECT.value
        elif any(kw in p_lower for kw in ["what is", "calculate", "research", "read", "battery"]):
            risk = ActionRisk.READ_ONLY.value

        # 4. Generate success conditions
        success_conditions = []
        if "youtube" in p_lower:
            success_conditions.append("YouTube is active in foreground")
            if "search" in p_lower:
                success_conditions.append("Search query results are displayed")
            if "first" in p_lower:
                success_conditions.append("First video item is opened")
        elif "calculator" in capabilities or any(char in p_lower for char in ["+", "-", "*", "/", "%"]):
            success_conditions.append("Mathematical computation verified")
        elif "research" in capabilities:
            success_conditions.append("Synthesized findings with citations generated")
        else:
            success_conditions.append(f"Task '{p_clean}' verified complete")

        return AgentObjective(
            goal=p_clean,
            success_conditions=success_conditions,
            constraints=["Safety policy enforced", "Bounded execution limits"],
            user_authorization={"authorized_by": "user", "scope": capabilities},
            risk_level=risk,
            required_capabilities=capabilities,
            is_ambiguous=is_ambiguous,
            ambiguity_reason=ambiguity_reason
        )
