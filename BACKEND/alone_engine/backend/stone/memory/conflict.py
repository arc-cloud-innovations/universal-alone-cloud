"""Stone 3.0 Memory Conflict Detection Engine.

Section 18:
Detects contradictory facts (e.g. Company name = ABC vs Company name = XYZ,
or language preference = English vs language preference = Telugu).
Identifies which existing memories should be superseded by a new fact.
"""

from __future__ import annotations
import re
from typing import List, Optional
from .models import Memory, MemoryCategory, MemoryType


class MemoryConflictDetector:
    """Detects when a new candidate memory contradicts existing active memories."""

    @staticmethod
    def detect_conflicts(
        candidate_content: str,
        candidate_category: str,
        existing_memories: List[Memory],
    ) -> List[Memory]:
        """Returns a list of existing active memories that conflict with candidate_content."""
        conflicts: List[Memory] = []
        cand_lower = candidate_content.lower()

        for mem in existing_memories:
            if mem.status != "active":
                continue

            mem_lower = mem.content.lower()

            # 1. Company Name Conflict
            if candidate_category == MemoryCategory.COMPANY.value and mem.category == MemoryCategory.COMPANY.value:
                # Both discuss company name/identity
                if ("company" in cand_lower or "work at" in cand_lower) and ("company" in mem_lower or "work at" in mem_lower):
                    if cand_lower != mem_lower:
                        conflicts.append(mem)
                        continue

            # 2. Preference Conflicts (e.g. language, response style)
            if mem.type == MemoryType.PREFERENCE.value or mem.category in (MemoryCategory.PREFERENCE.value, MemoryCategory.COMMUNICATION.value):
                # Language preference conflict
                if "language" in cand_lower and "language" in mem_lower:
                    if cand_lower != mem_lower:
                        conflicts.append(mem)
                        continue

                # Response style conflict (e.g., short answers vs detailed answers)
                if ("short answer" in cand_lower or "concise" in cand_lower) and ("detailed" in mem_lower or "verbose" in mem_lower):
                    conflicts.append(mem)
                    continue
                if ("detailed" in cand_lower or "in-depth" in cand_lower) and ("short" in mem_lower or "concise" in mem_lower):
                    conflicts.append(mem)
                    continue

            # 3. Direct Key-Value or Entity attribute conflict
            # Check pattern "X is Y" vs "X is Z"
            m1 = re.search(r"^(?:my\s+)?([a-z0-9_\s]{2,15})\s+(?:is|called|set\s+to)\s+(.+)$", cand_lower)
            m2 = re.search(r"^(?:my\s+)?([a-z0-9_\s]{2,15})\s+(?:is|called|set\s+to)\s+(.+)$", mem_lower)
            if m1 and m2:
                subject1 = m1.group(1).strip()
                subject2 = m2.group(1).strip()
                val1 = m1.group(2).strip()
                val2 = m2.group(2).strip()
                if subject1 == subject2 and val1 != val2:
                    conflicts.append(mem)

        return conflicts
