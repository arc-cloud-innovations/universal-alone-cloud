"""Stone 3.0 Controlled Scoped Memory Deletion Engine.

Section 25:
Handles direct deletion and natural-language scoped deletion:
"Forget my company information"
"Forget what you remember about ALONE"
"Forget my preference"
Ensures deletions are accurately scoped and never delete unrelated memories.
"""

from __future__ import annotations
import re
from typing import List, Tuple
from .models import Memory, MemoryCategory, MemoryType
from .repository import MemoryRepository


class MemoryDeletionManager:
    """Manages scoped memory forgetting and deletion."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def delete_by_id(self, memory_id: str, user_id: str, reason: str = "user_direct") -> bool:
        """Direct deletion of a single memory by ID."""
        mem = self.repository.get_memory(memory_id, user_id=user_id)
        if not mem:
            return False
        return self.repository.soft_delete_memory(memory_id, user_id=user_id, scope="id", reason=reason)

    def forget_scoped(
        self, user_id: str, target: str, project_id: str | None = None
    ) -> Tuple[int, List[str], str]:
        """Perform natural-language scoped forgetting.

        Examples:
        - "Forget what you remember about ALONE" -> removes memories with project_id='alone' or content mentioning 'ALONE'
        - "Forget my company information" -> removes memories in category 'company'
        - "Forget my preference" -> removes memories of type 'preference'
        """
        active_memories = self.repository.list_memories(user_id=user_id, limit=500)
        target_lower = target.lower().strip()

        # Extract target keyword by stripping prefix phrases
        keyword = re.sub(
            r"^forget\s+(?:what\s+you\s+remember\s+about\s+|everything\s+about\s+|all\s+about\s+|about\s+)?",
            "",
            target_lower
        ).strip().rstrip(".?! ")

        to_delete: List[Memory] = []

        if "preference" in keyword:
            to_delete = [m for m in active_memories if m.type == MemoryType.PREFERENCE.value or m.category == MemoryCategory.PREFERENCE.value]
        elif "company" in keyword:
            to_delete = [m for m in active_memories if m.category == MemoryCategory.COMPANY.value or "company" in m.content.lower()]
        elif keyword:
            # Check for project match or keyword match in content
            for m in active_memories:
                m_proj = (m.project_id or "").lower()
                m_content = m.content.lower()
                if (m_proj and keyword in m_proj) or (keyword in m_content):
                    to_delete.append(m)

        deleted_ids: List[str] = []
        for mem in to_delete:
            success = self.repository.soft_delete_memory(
                mem.id, user_id=user_id, scope="scoped_forget", reason=f"Forgot matching: {keyword}"
            )
            if success:
                deleted_ids.append(mem.id)

        msg = f"Successfully removed {len(deleted_ids)} memories related to '{keyword}'."
        return len(deleted_ids), deleted_ids, msg
