"""Task State Machine for ALONE Cloud Automation.
Enforces the lifecycle:
RECEIVED -> AUTHENTICATING -> ANALYZING -> PLANNING ->
WAITING_FOR_APPROVAL -> QUEUED -> RUNNING -> VERIFYING ->
COMPLETED / FAILED / BLOCKED -> RESPONSE_DELIVERED
"""

import logging
from typing import Set, Dict, Any, Optional
from datetime import datetime, timezone
from .task_models import TaskStatus

logger = logging.getLogger("alone.task_state_machine")

VALID_TRANSITIONS: Dict[TaskStatus, Set[TaskStatus]] = {
    TaskStatus.RECEIVED: {
        TaskStatus.AUTHENTICATING,
        TaskStatus.FAILED,
        TaskStatus.CANCELLED
    },
    TaskStatus.AUTHENTICATING: {
        TaskStatus.ANALYZING,
        TaskStatus.BLOCKED,
        TaskStatus.FAILED,
        TaskStatus.CANCELLED
    },
    TaskStatus.ANALYZING: {
        TaskStatus.PLANNING,
        TaskStatus.FAILED,
        TaskStatus.CANCELLED
    },
    TaskStatus.PLANNING: {
        TaskStatus.WAITING_FOR_APPROVAL,
        TaskStatus.QUEUED,
        TaskStatus.RUNNING,
        TaskStatus.FAILED,
        TaskStatus.CANCELLED
    },
    TaskStatus.WAITING_FOR_APPROVAL: {
        TaskStatus.QUEUED,
        TaskStatus.RUNNING,
        TaskStatus.BLOCKED,
        TaskStatus.CANCELLED,
        TaskStatus.FAILED
    },
    TaskStatus.QUEUED: {
        TaskStatus.RUNNING,
        TaskStatus.CANCELLED,
        TaskStatus.FAILED
    },
    TaskStatus.RUNNING: {
        TaskStatus.VERIFYING,
        TaskStatus.WAITING_FOR_APPROVAL,
        TaskStatus.FAILED,
        TaskStatus.BLOCKED,
        TaskStatus.CANCELLED
    },
    TaskStatus.VERIFYING: {
        TaskStatus.COMPLETED,
        TaskStatus.FAILED,
        TaskStatus.BLOCKED
    },
    TaskStatus.COMPLETED: {
        TaskStatus.RESPONSE_DELIVERED
    },
    TaskStatus.FAILED: {
        TaskStatus.RESPONSE_DELIVERED
    },
    TaskStatus.BLOCKED: {
        TaskStatus.QUEUED,
        TaskStatus.CANCELLED,
        TaskStatus.RESPONSE_DELIVERED
    },
    TaskStatus.CANCELLED: {
        TaskStatus.RESPONSE_DELIVERED
    },
    TaskStatus.RESPONSE_DELIVERED: set()
}


class TaskStateMachine:
    """Manages lifecycle transitions for a cloud task."""

    @staticmethod
    def can_transition(current: TaskStatus, target: TaskStatus) -> bool:
        if current == target:
            return True
        allowed = VALID_TRANSITIONS.get(current, set())
        return target in allowed

    @staticmethod
    def transition(
        task_data: Dict[str, Any],
        target_status: TaskStatus,
        reason: Optional[str] = None
    ) -> Dict[str, Any]:
        """Performs a verified transition and updates state timestamps."""
        current_str = task_data.get("status", TaskStatus.RECEIVED.value)
        try:
            current_status = TaskStatus(current_str)
        except ValueError:
            current_status = TaskStatus.RECEIVED

        if not TaskStateMachine.can_transition(current_status, target_status):
            logger.warning(
                f"Invalid task state transition requested: {current_status} -> {target_status}. Allowed: {VALID_TRANSITIONS.get(current_status)}"
            )
            # Safe recovery: allow transition to FAILED or CANCELLED from any non-terminal state
            if target_status in {TaskStatus.FAILED, TaskStatus.CANCELLED} and current_status != TaskStatus.RESPONSE_DELIVERED:
                logger.info(f"Permitting emergency transition to {target_status}")
            else:
                raise ValueError(f"Cannot transition task from {current_status} to {target_status}")

        now_iso = datetime.now(timezone.utc).isoformat()
        task_data["status"] = target_status.value
        task_data["updated_at"] = now_iso

        if target_status == TaskStatus.RUNNING and not task_data.get("started_at"):
            task_data["started_at"] = now_iso
        elif target_status in {TaskStatus.COMPLETED, TaskStatus.FAILED, TaskStatus.CANCELLED}:
            task_data["completed_at"] = now_iso

        # Log transition in checkpoints
        checkpoints = task_data.get("checkpoints", [])
        checkpoints.append({
            "from_status": current_status.value,
            "to_status": target_status.value,
            "reason": reason or "",
            "timestamp": now_iso
        })
        task_data["checkpoints"] = checkpoints

        return task_data

