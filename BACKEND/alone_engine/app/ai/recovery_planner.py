"""
ALONE — Recovery Planner
Generates adaptive recovery strategies when action execution fails, preventing infinite loops.
"""

from typing import List, Dict, Any, Optional
from app.ai.schemas import PrimitiveAction, ActionType, TaskPlan, ExecutionResult
from app.ai.stone_client import get_stone_client
from app.ai.prompt_manager import PromptManager
from app.ai.structured_output import StructuredOutputValidator
from app.utils.logger import get_logger

logger = get_logger("ai.recovery_planner")

class RecoveryPlanner:
    """Creates alternative recovery plans when actions encounter execution or verification errors."""

    MAX_RETRIES_PER_TARGET = 2

    def __init__(self):
        self.client = get_stone_client()
        self.attempts: Dict[str, int] = {}

    def plan_recovery(
        self,
        task_id: str,
        failed_action: PrimitiveAction,
        error_result: ExecutionResult,
        context: Dict[str, Any]
    ) -> Optional[List[PrimitiveAction]]:
        """Devises an alternative plan or fallback strategy."""
        key = f"{failed_action.type.value}:{failed_action.target}"
        current_attempts = self.attempts.get(key, 0) + 1
        self.attempts[key] = current_attempts

        if current_attempts > self.MAX_RETRIES_PER_TARGET:
            logger.warning(f"Maximum recovery attempts exceeded for {key}. Halting recovery.")
            return [
                PrimitiveAction(
                    type=ActionType.ASK_USER,
                    target="clarification",
                    parameters={"message": f"I was unable to {failed_action.type.value} '{failed_action.target}'. Would you like me to try another approach?"}
                )
            ]

        act_type = failed_action.type.value
        target = failed_action.target or ""

        # Deterministic domain fallbacks for UI actions
        if act_type == "FIND":
            # If target element not found, re-observe, try accessibility role, then shortcut
            return [
                PrimitiveAction(type=ActionType.OBSERVE, target="active_screen"),
                PrimitiveAction(type=ActionType.FIND, target=target, parameters={"fallback_mode": "fuzzy_text"}),
                PrimitiveAction(type=ActionType.VERIFY, condition="target_found")
            ]

        elif act_type == "CLICK":
            # If click failed, focus element first or use Enter key
            return [
                PrimitiveAction(type=ActionType.OBSERVE, target="active_window"),
                PrimitiveAction(type=ActionType.FOCUS, target=target),
                PrimitiveAction(type=ActionType.KEYPRESS, key="RETURN")
            ]

        elif act_type == "OPEN_APPLICATION":
            # Fallback to Spotlight search
            return [
                PrimitiveAction(type=ActionType.KEYPRESS, key="SPACE", parameters={"modifiers": ["COMMAND"]}),
                PrimitiveAction(type=ActionType.WAIT, parameters={"duration": 0.5}),
                PrimitiveAction(type=ActionType.TYPE, text=target),
                PrimitiveAction(type=ActionType.KEYPRESS, key="RETURN")
            ]

        elif act_type == "OPEN_URL":
            # Browser navigation retry with explicit default browser activation
            return [
                PrimitiveAction(type=ActionType.OPEN_APPLICATION, target="Google Chrome"),
                PrimitiveAction(type=ActionType.KEYPRESS, key="L", parameters={"modifiers": ["COMMAND"]}),
                PrimitiveAction(type=ActionType.TYPE, text=target),
                PrimitiveAction(type=ActionType.KEYPRESS, key="RETURN")
            ]

        # LLM Cognitive Recovery Reasoning
        try:
            prompt = PromptManager.build_recovery_prompt(
                action=act_type,
                target=target,
                error=error_result.error or "Action failed verification",
                context=context
            )
            raw = self.client.complete(prompt, temperature=0.1)
            parsed = StructuredOutputValidator.validate_json(raw, TaskPlan)
            if parsed and parsed.actions:
                return parsed.actions
        except Exception as e:
            logger.error(f"Cognitive recovery planning error: {e}")

        # Safe fallback
        return [
            PrimitiveAction(type=ActionType.OBSERVE, target="system"),
            PrimitiveAction(type=ActionType.ASK_USER, target="manual_confirmation", parameters={"error": error_result.error})
        ]

    def reset(self):
        """Resets attempt counters."""
        self.attempts.clear()
