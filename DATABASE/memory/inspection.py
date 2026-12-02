"""Stone 3.0 Memory Inspection Service.

Section 23:
Enables users and administrative interfaces to query and inspect active memories
with granular metadata filters (type, category, project, importance, etc.).
"""

from __future__ import annotations
from typing import List, Optional
from .models import Memory
from .schemas import MemorySearchFilters
from .repository import MemoryRepository


class MemoryInspector:
    """Provides filtered inspection of stored memories."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def inspect_memories(
        self,
        user_id: str,
        memory_type: Optional[str] = None,
        category: Optional[str] = None,
        project_id: Optional[str] = None,
        min_importance: Optional[float] = None,
        status: Optional[str] = "active",
        limit: int = 50,
        offset: int = 0,
    ) -> List[Memory]:
        filters = MemorySearchFilters(
            type=memory_type,
            category=category,
            project_id=project_id,
            min_importance=min_importance,
            status=status,
        )
        return self.repository.list_memories(
            user_id=user_id, filters=filters, limit=limit, offset=offset
        )
