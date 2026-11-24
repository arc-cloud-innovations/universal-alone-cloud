"""Stone 3.0 Memory Updater & Versioning Engine.

Section 19 & 20:
Handles updates, superseding conflicting memories, deduplication,
and version tracking.
"""

from __future__ import annotations
from typing import List, Optional, Tuple
from .models import Memory, MemoryStatus
from .repository import MemoryRepository
from .conflict import MemoryConflictDetector


class MemoryUpdater:
    """Manages memory updating, deduplication, and version transitions."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def find_duplicate(
        self, candidate_content: str, existing_memories: List[Memory]
    ) -> Optional[Memory]:
        """Section 20: Detect exact or near-duplicate active memory."""
        cand_clean = " ".join(candidate_content.lower().split())
        for mem in existing_memories:
            if mem.status != MemoryStatus.ACTIVE.value:
                continue
            mem_clean = " ".join(mem.content.lower().split())
            if cand_clean == mem_clean:
                return mem
        return None

    def apply_update_or_conflict(
        self,
        candidate_content: str,
        candidate_category: str,
        user_id: str,
        source: str = "conversation",
    ) -> Tuple[List[str], Optional[Memory]]:
        """Checks for duplicate or conflicting active memories.

        - If duplicate: updates existing memory's last_accessed and boosts confidence.
        - If conflict: marks old conflicting memory as 'superseded' with change history.
        Returns (superseded_memory_ids, duplicate_memory_to_update_or_none).
        """
        existing = self.repository.list_memories(user_id=user_id, limit=200)

        # 1. Duplicate check
        duplicate = self.find_duplicate(candidate_content, existing)
        if duplicate:
            duplicate.confidence = min(1.0, duplicate.confidence + 0.05)
            self.repository.update_memory(duplicate, change_source="duplicate_reinforcement")
            return [], duplicate

        # 2. Conflict check
        conflicts = MemoryConflictDetector.detect_conflicts(
            candidate_content=candidate_content,
            candidate_category=candidate_category,
            existing_memories=existing,
        )

        superseded_ids = []
        for conf in conflicts:
            conf.status = MemoryStatus.SUPERSEDED.value
            self.repository.update_memory(
                conf, change_source=f"superseded_by_new_fact:{source}"
            )
            superseded_ids.append(conf.id)

        return superseded_ids, None
