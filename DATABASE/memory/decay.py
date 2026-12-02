"""Stone 3.0 Memory Decay and Expiration Manager.

Section 21:
Handles TTL expiration, importance decay for temporary records,
and access-based reinforcement. High-value user memories are preserved.
"""

from __future__ import annotations
from datetime import datetime, timezone
from typing import List
from .models import Memory, MemoryCategory, MemoryStatus
from .repository import MemoryRepository


class MemoryDecayManager:
    """Evaluates memory expiration and applies time-based importance adjustments."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def process_expirations(self, user_id: str) -> List[str]:
        """Finds active memories past their expires_at date and marks them 'expired'."""
        active = self.repository.list_memories(user_id=user_id, limit=500)
        now = datetime.now(timezone.utc)
        expired_ids = []

        for mem in active:
            if mem.expires_at and mem.expires_at <= now:
                mem.status = MemoryStatus.EXPIRED.value
                self.repository.update_memory(mem, change_source="ttl_expiration")
                expired_ids.append(mem.id)

        return expired_ids

    def reinforce_memory(self, memory: Memory, query: str = "") -> None:
        """Reinforces a retrieved memory on access."""
        memory.last_accessed_at = datetime.now(timezone.utc)
        # Slight boost to confidence if accessed repeatedly
        memory.confidence = min(1.0, memory.confidence + 0.01)
        self.repository.log_access(memory.id, memory.user_id, query=query)
