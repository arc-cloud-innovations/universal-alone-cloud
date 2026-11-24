"""
ALONE — Task Memory
Persists past task plans, execution metrics, and workflow patterns.
"""

import time
from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field


class CompletedTaskMemory(BaseModel):
    task_id: str
    user_request: str
    intent: str
    actions_taken: List[str]
    success: bool
    completion_summary: str
    timestamp: float = Field(default_factory=time.time)


class TaskMemory:
    """Retains historical task records to improve recurring plan generation."""

    def __init__(self, capacity: int = 100):
        self.capacity = capacity
        self._history: List[CompletedTaskMemory] = []

    def record_task(self, task_id: str, request: str, intent: str, actions: List[str], success: bool, summary: str):
        self._history.append(CompletedTaskMemory(
            task_id=task_id,
            user_request=request,
            intent=intent,
            actions_taken=actions,
            success=success,
            completion_summary=summary
        ))
        if len(self._history) > self.capacity:
            self._history.pop(0)

    def find_similar(self, query: str, limit: int = 3) -> List[CompletedTaskMemory]:
        q_lower = query.lower()
        matches = [t for t in self._history if any(word in t.user_request.lower() for word in q_lower.split())]
        return matches[-limit:]
