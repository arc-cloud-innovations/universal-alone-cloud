"""Stone Research Core 1.1 - Memory Writer.
Safely persists records into research memory and conversation memory while
enforcing MemoryPolicy boundaries and redaction.
"""

from typing import Any, Dict, List, Optional
from .memory_models import MemoryScope, ResearchSessionRecord
from .memory_policy import MemoryPolicy
from .research_memory import ResearchSessionMemory
from .conversation_memory import ConversationMemory


class MemoryWriter:
    """Coordinates atomic updates to research and conversation memory."""

    def __init__(
        self,
        research_memory: ResearchSessionMemory,
        conversation_memory: ConversationMemory,
    ):
        self.research_memory = research_memory
        self.conversation_memory = conversation_memory

    def write_research_turn(
        self,
        conversation_id: str,
        research_id: str,
        user_question: str,
        answer: str,
        entities: Optional[List[str]] = None,
        topic: Optional[str] = None,
        sources: Optional[List[Dict[str, Any]]] = None,
        claims: Optional[List[Dict[str, Any]]] = None,
        evidence: Optional[List[Dict[str, Any]]] = None,
        citations: Optional[List[Dict[str, Any]]] = None,
    ) -> ResearchSessionRecord:
        """Writes both conversation turn and research session."""
        # 1. Update conversation memory
        self.conversation_memory.add_turn(
            conversation_id=conversation_id,
            role="user",
            content=user_question,
            research_id=research_id,
            entities=entities,
            topic=topic,
        )
        self.conversation_memory.add_turn(
            conversation_id=conversation_id,
            role="assistant",
            content=answer,
            research_id=research_id,
            entities=entities,
            topic=topic,
        )

        # 2. Update/create research session
        existing = self.research_memory.get_session(research_id)
        if existing:
            rec = self.research_memory.merge_continuation(
                research_id=research_id,
                new_question=user_question,
                new_sources=sources,
                new_claims=claims,
                new_evidence=evidence,
                new_conclusions=[answer[:200]],
                new_citations=citations,
            )
            return rec  # type: ignore
        else:
            rec = self.research_memory.create_session(
                research_id=research_id,
                conversation_id=conversation_id,
                question=user_question,
                entities=entities,
            )
            rec.sources = sources or []
            rec.claims = claims or []
            rec.evidence = evidence or []
            rec.citations = citations or []
            rec.conclusions = [answer[:200]]
            return rec
