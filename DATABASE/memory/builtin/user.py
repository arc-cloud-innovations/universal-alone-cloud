"""Stone 3.0 User & Identity Memory Handler."""

from __future__ import annotations
import uuid
from typing import List, Optional
from ..models import Memory, MemoryCategory, MemoryType, MemorySource
from ..repository import MemoryRepository


class UserMemoryHandler:
    """Handles semantic user identity and biographical memories."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def remember_user_fact(
        self,
        user_id: str,
        fact: str,
        category: str = MemoryCategory.IDENTITY.value,
        importance: float = 0.9,
    ) -> Memory:
        mem = Memory(
            id=f"usr_{uuid.uuid4().hex[:12]}",
            user_id=user_id,
            type=MemoryType.SEMANTIC.value,
            category=category,
            content=fact,
            importance=importance,
            confidence=1.0,
            source=MemorySource.EXPLICIT_USER.value,
        )
        return self.repository.create_memory(mem)

    def get_user_facts(self, user_id: str) -> List[Memory]:
        return self.repository.list_memories(
            user_id=user_id,
            filters=None,
            limit=50,
        )
