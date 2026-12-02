"""Stone 3.0 Task Memory Handler.

Section 16:
Integrates with Stone 2.0 tasks, recording concise summaries upon task completion.
"""

from __future__ import annotations
import uuid
from typing import Any, Dict, List, Optional
from ..models import Memory, MemoryCategory, MemoryType, MemorySource
from ..repository import MemoryRepository
from ..schemas import MemorySearchFilters


class TaskMemoryHandler:
    """Handles task outcome and execution history persistence."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def record_task_outcome(
        self,
        user_id: str,
        task_id: str,
        goal: str,
        result_summary: str,
        status: str = "completed",
        project_id: Optional[str] = None,
        structured_data: Optional[Dict[str, Any]] = None,
    ) -> Memory:
        mem = Memory(
            id=f"tsk_{uuid.uuid4().hex[:12]}",
            user_id=user_id,
            type=MemoryType.TASK.value,
            category=MemoryCategory.TASK.value,
            content=f"Task '{goal}' status {status}: {result_summary}",
            task_id=task_id,
            project_id=project_id,
            importance=0.75,
            confidence=1.0,
            source=MemorySource.TASK.value,
            structured_data=structured_data or {"goal": goal, "status": status},
        )
        return self.repository.create_memory(mem)

    def get_task_memories(self, user_id: str, task_id: str) -> List[Memory]:
        filters = MemorySearchFilters(task_id=task_id, status="active")
        return self.repository.list_memories(user_id=user_id, filters=filters, limit=20)
