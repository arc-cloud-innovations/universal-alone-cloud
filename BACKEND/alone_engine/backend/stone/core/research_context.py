"""Research session context for conversational continuity (Section 25 & 38)."""
from typing import Dict, Any, List, Optional
from pydantic import BaseModel, Field
import time


class PriorResearchContext(BaseModel):
    last_topic: Optional[str] = None
    last_entities: List[str] = Field(default_factory=list)
    last_answer_snippet: Optional[str] = None
    last_evidence_summary: Optional[str] = None
    timestamp: float = Field(default_factory=time.time)


class ResearchContextManager:
    """Maintains active conversation research state across turns."""

    def __init__(self):
        self._contexts: Dict[str, PriorResearchContext] = {}

    def get_context(self, conversation_id: str) -> Optional[PriorResearchContext]:
        return self._contexts.get(conversation_id)

    def update_context(
        self,
        conversation_id: str,
        topic: str,
        entities: List[str],
        answer_snippet: str
    ) -> None:
        self._contexts[conversation_id] = PriorResearchContext(
            last_topic=topic,
            last_entities=entities,
            last_answer_snippet=answer_snippet[:400]
        )


context_manager = ResearchContextManager()
