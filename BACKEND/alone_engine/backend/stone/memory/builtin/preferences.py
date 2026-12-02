"""Stone 3.0 Preferences Memory Handler."""

from __future__ import annotations
import uuid
from typing import List, Optional
from ..models import Memory, MemoryCategory, MemoryType, MemorySource
from ..repository import MemoryRepository
from ..schemas import MemorySearchFilters


class PreferencesMemoryHandler:
    """Handles communication, formatting, and workflow preference memories."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def set_preference(
        self,
        user_id: str,
        preference: str,
        category: str = MemoryCategory.PREFERENCE.value,
        importance: float = 0.85,
    ) -> Memory:
        mem = Memory(
            id=f"pref_{uuid.uuid4().hex[:12]}",
            user_id=user_id,
            type=MemoryType.PREFERENCE.value,
            category=category,
            content=preference,
            importance=importance,
            confidence=1.0,
            source=MemorySource.EXPLICIT_USER.value,
        )
        return self.repository.create_memory(mem)

    def get_preferences(self, user_id: str) -> List[Memory]:
        filters = MemorySearchFilters(type=MemoryType.PREFERENCE.value, status="active")
        return self.repository.list_memories(user_id=user_id, filters=filters, limit=30)
