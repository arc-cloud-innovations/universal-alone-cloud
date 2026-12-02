"""Idempotent execution event manager."""

import time
from dataclasses import dataclass, field
from typing import Any, Dict, List


@dataclass
class ExecutionEvent:
    event_id: str
    task_id: str
    sequence_number: int
    event_type: str
    message: str
    payload: Dict[str, Any] = field(default_factory=dict)
    timestamp_ms: int = field(default_factory=lambda: int(time.time() * 1000))


class ExecutionEventManager:
    """Records and deduplicates task execution events by event_id."""

    def __init__(self) -> None:
        self._events: Dict[str, List[ExecutionEvent]] = {}
        self._seen_event_ids: set[str] = set()

    def publish(self, event: ExecutionEvent) -> bool:
        if event.event_id in self._seen_event_ids:
            return False
        self._seen_event_ids.add(event.event_id)
        self._events.setdefault(event.task_id, []).append(event)
        return True

    def list_events(self, task_id: str) -> List[ExecutionEvent]:
        return list(self._events.get(task_id, []))
