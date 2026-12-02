"""ALONE Orchestration — Task Lifecycle State Machine."""

from typing import Dict, Set

ALLOWED_TRANSITIONS: Dict[str, Set[str]] = {
    "CREATED": {"QUEUED", "PENDING", "DISPATCHING", "CANCELLED", "FAILED"},
    "QUEUED": {"DISPATCHING", "WAITING_FOR_CONNECTION", "CANCELLED", "FAILED"},
    "PENDING": {"QUEUED", "DISPATCHING", "RUNNING", "CANCELLED", "FAILED"},
    "WAITING_FOR_CONNECTION": {"QUEUED", "DISPATCHING", "CANCELLED", "FAILED"},
    "DISPATCHING": {"DELIVERED", "ACCEPTED", "RUNNING", "RETRYING", "CANCELLED", "FAILED"},
    "DELIVERED": {"ACCEPTED", "RUNNING", "RETRYING", "CANCELLED", "FAILED"},
    "ACCEPTED": {"RUNNING", "WAITING_FOR_APPROVAL", "PAUSED", "RETRYING", "CANCELLED", "FAILED"},
    "RUNNING": {"WAITING_FOR_APPROVAL", "PAUSED", "VERIFYING", "RETRYING", "SUCCEEDED", "COMPLETED", "FAILED", "BLOCKED", "CANCELLED"},
    "WAITING_FOR_APPROVAL": {"RUNNING", "PAUSED", "CANCELLED", "FAILED", "BLOCKED"},
    "PAUSED": {"RUNNING", "CANCELLED", "FAILED"},
    "RETRYING": {"QUEUED", "DISPATCHING", "RUNNING", "FAILED", "CANCELLED"},
    "VERIFYING": {"COMPLETED", "SUCCEEDED", "FAILED", "BLOCKED"},
    "COMPLETED": set(),
    "SUCCEEDED": set(),
    "FAILED": {"RETRYING"},
    "BLOCKED": {"RUNNING", "CANCELLED", "FAILED"},
    "CANCELLED": set(),
}


def can_transition(current: str, target: str) -> bool:
    cur = (current or "CREATED").upper()
    tgt = (target or "").upper()
    if cur == tgt:
        return True
    return tgt in ALLOWED_TRANSITIONS.get(cur, set())
