"""Stone 3.0 Project Memory Handler.

Section 15:
Scoping memories to specific projects (e.g. ALONE, Luvilo, etc.).
"""

from __future__ import annotations
import uuid
from typing import List, Optional
from ..models import Memory, MemoryCategory, MemoryType, MemorySource
from ..repository import MemoryRepository
from ..schemas import MemorySearchFilters


class ProjectMemoryHandler:
    """Handles project-specific memory persistence and scoping."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def remember_project_fact(
        self,
        user_id: str,
        project_id: str,
        fact: str,
        importance: float = 0.85,
    ) -> Memory:
        mem = Memory(
            id=f"proj_{uuid.uuid4().hex[:12]}",
            user_id=user_id,
            type=MemoryType.PROJECT.value,
            category=MemoryCategory.PROJECT.value,
            content=fact,
            project_id=project_id,
            importance=importance,
            confidence=1.0,
            source=MemorySource.EXPLICIT_USER.value,
        )
        return self.repository.create_memory(mem)

    def get_project_memories(
        self, user_id: str, project_id: str
    ) -> List[Memory]:
        filters = MemorySearchFilters(project_id=project_id, status="active")
        return self.repository.list_memories(user_id=user_id, filters=filters, limit=50)
