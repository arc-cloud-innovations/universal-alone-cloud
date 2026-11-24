"""Stone Research Core 1.1 - Research Session Memory.
Persists and manages independent research sessions containing objectives,
queries, sources, claims, evidence, contradictions, conclusions, and open questions.
"""

from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
from .memory_models import ResearchSessionRecord, ResearchObjectiveRecord
from .memory_policy import MemoryPolicy, MemoryScope


class ResearchSessionMemory:
    """Manages independent, granular research session records."""

    def __init__(self):
        self._sessions: Dict[str, ResearchSessionRecord] = {}

    def create_session(
        self,
        research_id: str,
        conversation_id: str,
        question: str,
        objectives: Optional[List[str]] = None,
        entities: Optional[List[str]] = None,
    ) -> ResearchSessionRecord:
        """Initializes a new research session record."""
        objs = []
        if objectives:
            for idx, obj in enumerate(objectives):
                objs.append(
                    ResearchObjectiveRecord(
                        objective_id=f"obj_{idx+1}",
                        description=obj,
                        status="open",
                    )
                )

        rec = ResearchSessionRecord(
            research_id=research_id,
            conversation_id=conversation_id,
            question=question,
            objectives=objs,
            entities=entities or [],
        )
        self._sessions[research_id] = rec
        return rec

    def get_session(self, research_id: str) -> Optional[ResearchSessionRecord]:
        """Retrieves a research session by ID."""
        return self._sessions.get(research_id)

    def merge_continuation(
        self,
        research_id: str,
        new_question: str,
        new_queries: Optional[List[str]] = None,
        new_sources: Optional[List[Dict[str, Any]]] = None,
        new_claims: Optional[List[Dict[str, Any]]] = None,
        new_evidence: Optional[List[Dict[str, Any]]] = None,
        new_conclusions: Optional[List[str]] = None,
        new_uncertainties: Optional[List[str]] = None,
        new_citations: Optional[List[Dict[str, Any]]] = None,
    ) -> Optional[ResearchSessionRecord]:
        """Merges new continuation research data into an existing session."""
        rec = self._sessions.get(research_id)
        if not rec:
            return None

        rec.question = f"{rec.question} -> {new_question}"
        rec.updated_at = datetime.now(timezone.utc).isoformat()

        if new_queries:
            for q in new_queries:
                if q not in rec.queries:
                    rec.queries.append(q)

        if new_sources:
            existing_urls = {s.get("url") for s in rec.sources}
            for s in new_sources:
                if s.get("url") not in existing_urls:
                    rec.sources.append(s)
                    existing_urls.add(s.get("url"))

        if new_claims:
            rec.claims.extend(new_claims)

        if new_evidence:
            rec.evidence.extend(new_evidence)

        if new_conclusions:
            rec.conclusions.extend(new_conclusions)

        if new_uncertainties:
            rec.uncertainties = new_uncertainties

        if new_citations:
            rec.citations.extend(new_citations)

        return rec

    def clear_session(self, research_id: str) -> bool:
        """Removes a session record for user privacy/deletion requests."""
        if research_id in self._sessions:
            del self._sessions[research_id]
            return True
        return False
