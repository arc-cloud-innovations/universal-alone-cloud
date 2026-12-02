"""Stone 3.0 Research Memory Handler.

Section 17:
Integrates with Stone 1.0/1.1 research findings, claims, sources, and queries.
"""

from __future__ import annotations
import uuid
from typing import Any, Dict, List, Optional
from ..models import Memory, MemoryCategory, MemoryType, MemorySource
from ..repository import MemoryRepository
from ..schemas import MemorySearchFilters


class ResearchMemoryHandler:
    """Handles research summary persistence with provenance and confidence."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def record_research_summary(
        self,
        user_id: str,
        research_id: str,
        topic: str,
        summary: str,
        confidence: float = 0.90,
        sources: Optional[List[str]] = None,
        project_id: Optional[str] = None,
    ) -> Memory:
        mem = Memory(
            id=f"res_{uuid.uuid4().hex[:12]}",
            user_id=user_id,
            type=MemoryType.RESEARCH.value,
            category=MemoryCategory.RESEARCH.value,
            content=f"Research on '{topic}': {summary}",
            research_id=research_id,
            project_id=project_id,
            importance=0.80,
            confidence=confidence,
            source=MemorySource.RESEARCH.value,
            structured_data={
                "topic": topic,
                "sources": sources or [],
            },
        )
        return self.repository.create_memory(mem)

    def get_research_memories(
        self, user_id: str, research_id: Optional[str] = None
    ) -> List[Memory]:
        filters = MemorySearchFilters(
            type=MemoryType.RESEARCH.value,
            research_id=research_id,
            status="active",
        )
        return self.repository.list_memories(user_id=user_id, filters=filters, limit=30)
