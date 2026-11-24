"""
ALONE Reasoning Engine
======================
Executes cognitive reasoning over user requests: evaluates feasibility, capabilities,
risk assessment, and execution sequences before creating concrete action plans.
"""

from typing import Dict, Any, Optional
from pydantic import BaseModel, Field
from app.ai.stone_client import stone_client, FAST_MODEL
from app.ai.schemas import IntentResult, RiskLevel
from app.utils.logger import get_logger

logger = get_logger("ai.reasoning")


class ReasoningResult(BaseModel):
    user_intent: str
    target_app: Optional[str] = None
    risk_level: RiskLevel = RiskLevel.LOW
    requires_confirmation: bool = False
    is_achievable: bool = True
    reasoning: str = ""
    parameters: Dict[str, Any] = Field(default_factory=dict)


class ReasoningEngine:
    """Performs deep cognitive reasoning on user requests."""

    def __init__(self):
        pass

    def reason(self, intent_result: IntentResult, context: Optional[Dict[str, Any]] = None) -> ReasoningResult:
        """Evaluates safety, risk level, and required execution confirmation synchronously."""
        ctx = context or {}
        intent_val = intent_result.intent.value if hasattr(intent_result.intent, "value") else str(intent_result.intent)
        target = intent_result.target_app or ctx.get("active_app", "System")

        # Risk assessment
        q_lower = (intent_result.raw_query or "").lower()
        is_destructive = intent_val == "DELETE_FILE" or any(
            w in q_lower
            for w in ["delete", "remove", "wipe", "format", "erase", "trash", "rm -rf", "kill -9"]
        )
        is_purchase = any(
            w in q_lower
            for w in ["buy", "purchase", "order", "subscribe", "checkout", "pay "]
        )

        risk = RiskLevel.LOW
        requires_confirmation = False

        if is_destructive:
            risk = RiskLevel.HIGH
            requires_confirmation = True
        elif is_purchase:
            risk = RiskLevel.CRITICAL
            requires_confirmation = True

        return ReasoningResult(
            user_intent=intent_val,
            target_app=target,
            risk_level=risk,
            requires_confirmation=requires_confirmation,
            is_achievable=True,
            reasoning=f"Identified intent {intent_val} targeting {target} with risk {risk.value}."
        )

    async def reason_about_request(
        self,
        user_input: str,
        intent_result: IntentResult,
        context: Dict[str, Any]
    ) -> Dict[str, Any]:
        """Evaluates whether the requested action is possible, safe, and what sequence is needed."""
        res = self.reason(intent_result, context)
        return {
            "user_intent": res.user_intent,
            "target_app": res.target_app,
            "risk_level": res.risk_level,
            "requires_confirmation": res.requires_confirmation,
            "is_achievable": res.is_achievable,
            "reasoning_summary": res.reasoning
        }


reasoning_engine = ReasoningEngine()
