"""
Failure Recovery & Resilience Engine for CONTROL STONE 1.0.
Determines recovery actions (RETRY, REPLAN, REQUEST_PERMISSION, ASK_USER, ABORT)
when an Android operation encounters failure, timeout, or missing permission.
"""

from typing import Dict, Any, Optional
from brain.schemas.control.models import RecoveryStrategy, AndroidActionStep


class RecoveryEngine:
    """Manages failure mitigation and prevents infinite loops on stuck UI states."""

    MAX_RETRIES = 2

    def __init__(self):
        self._retry_counts: Dict[str, int] = {}

    def determine_strategy(
        self,
        step: AndroidActionStep,
        error_message: str,
        observed_state: Dict[str, Any]
    ) -> RecoveryStrategy:
        step_id = f"{step.action.value}:{step.target or ''}"
        count = self._retry_counts.get(step_id, 0)

        # 1. Missing permission
        if "permission" in error_message.lower() or "denied" in error_message.lower():
            return RecoveryStrategy.REQUEST_PERMISSION

        # 2. UI Changed unexpectedly
        if "element not found" in error_message.lower() or observed_state.get("dialog_visible"):
            if count < self.MAX_RETRIES:
                self._retry_counts[step_id] = count + 1
                return RecoveryStrategy.REPLAN
            return RecoveryStrategy.ASK_USER

        # 3. High-risk user confirmation required
        if "confirmation" in error_message.lower():
            return RecoveryStrategy.ASK_USER

        # 4. Standard transient failure
        if count < self.MAX_RETRIES:
            self._retry_counts[step_id] = count + 1
            return RecoveryStrategy.RETRY

        return RecoveryStrategy.ABORT
