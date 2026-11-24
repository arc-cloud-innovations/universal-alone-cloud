"""AI Brain Reasoning Engine for ALONE.

Routes reasoning, risk assessment, permission verification, and feasibility checks
through ModelRouter (powered by STONE 1.0).
"""
import logging
from typing import Any, Dict, List, Optional
from backend.ai.router.routing_policy import TaskType
from backend.ai.router.model_router import ModelRouter

logger = logging.getLogger("alone.ai.reasoning")


class BrainReasoningEngine:
    """Evaluates safety, risk, context, and permissions for agent actions."""

    def __init__(self, router: Optional[ModelRouter] = None):
        self._router = router

    @property
    def router(self) -> ModelRouter:
        if self._router is None:
            from backend.ai.brain import AIBrain
            self._router = AIBrain.get_instance().router
        return self._router

    async def reason(
        self,
        intent: str,
        parameters: Optional[Dict[str, Any]] = None,
        context: Optional[Dict[str, Any]] = None,
        granted_permissions: Optional[List[str]] = None,
    ) -> Dict[str, Any]:
        """Perform cognitive reasoning over intent, risk, and device security policies."""
        prompt = (
            f"Evaluate risk and execution requirements for action:\n"
            f"Intent: {intent}\n"
            f"Parameters: {parameters or {}}\n"
            f"Context: {context or {}}\n"
            f"Granted Permissions: {granted_permissions or []}\n\n"
            f"Analyze:\n"
            f"1. Risk Level (LOW, MEDIUM, HIGH, CRITICAL)\n"
            f"2. Does this require explicit user confirmation?\n"
            f"3. Are missing permissions required?\n"
            f"4. Potential side effects or security concerns."
        )

        response = await self.router.generate(
            prompt=prompt,
            task_type=TaskType.REASONING,
            system_prompt="You are ALONE's Cognitive Reasoning Engine. Evaluate security, safety, and operational logic.",
            temperature=0.1,
        )

        return {
            "intent": intent,
            "analysis": response.content,
            "provider": response.provider_name,
            "model": response.model_name,
            "latency_ms": response.latency_ms,
        }


# Aliases for backward compatibility
ReasoningEngine = BrainReasoningEngine
