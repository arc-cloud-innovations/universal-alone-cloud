"""Stone Research Core 1.1 - Memory Models.
Defines isolated data models for Conversation Memory, Research Session Memory,
Long-Term User Memory, and Web Knowledge Cache.
"""

from dataclasses import dataclass, field
from datetime import datetime, timezone
from enum import Enum
from typing import Any, Dict, List, Optional


class MemoryScope(str, Enum):
    CONVERSATION = "conversation"
    RESEARCH_SESSION = "research_session"
    LONG_TERM_USER = "long_term_user"
    WEB_CACHE = "web_cache"


@dataclass
class ResearchObjectiveRecord:
    objective_id: str
    description: str
    status: str = "open"  # open, satisfied, partial
    required_claims: List[str] = field(default_factory=list)
    evidence_ids: List[str] = field(default_factory=list)


@dataclass
class ResearchSessionRecord:
    research_id: str
    conversation_id: str
    question: str
    objectives: List[ResearchObjectiveRecord] = field(default_factory=list)
    queries: List[str] = field(default_factory=list)
    sources: List[Dict[str, Any]] = field(default_factory=list)
    claims: List[Dict[str, Any]] = field(default_factory=list)
    evidence: List[Dict[str, Any]] = field(default_factory=list)
    entities: List[str] = field(default_factory=list)
    conclusions: List[str] = field(default_factory=list)
    uncertainties: List[str] = field(default_factory=list)
    citations: List[Dict[str, Any]] = field(default_factory=list)
    created_at: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())
    updated_at: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())

    def to_dict(self) -> Dict[str, Any]:
        return {
            "research_id": self.research_id,
            "conversation_id": self.conversation_id,
            "question": self.question,
            "objectives": [
                {
                    "objective_id": o.objective_id,
                    "description": o.description,
                    "status": o.status,
                    "required_claims": o.required_claims,
                    "evidence_ids": o.evidence_ids,
                }
                for o in self.objectives
            ],
            "queries": self.queries,
            "sources": self.sources,
            "claims": self.claims,
            "evidence": self.evidence,
            "entities": self.entities,
            "conclusions": self.conclusions,
            "uncertainties": self.uncertainties,
            "citations": self.citations,
            "created_at": self.created_at,
            "updated_at": self.updated_at,
        }


@dataclass
class ConversationTurnRecord:
    turn_id: str
    role: str  # user or assistant
    content: str
    timestamp: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())
    research_id: Optional[str] = None
    entities_mentioned: List[str] = field(default_factory=list)
    topic: Optional[str] = None


@dataclass
class ConversationMemorySummary:
    conversation_id: str
    conversation_summary: str = ""
    active_entities: List[str] = field(default_factory=list)
    active_topics: List[str] = field(default_factory=list)
    recent_questions: List[str] = field(default_factory=list)
    recent_answers: List[str] = field(default_factory=list)
    active_research_sessions: List[str] = field(default_factory=list)
    updated_at: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())

    def to_dict(self) -> Dict[str, Any]:
        return {
            "conversation_id": self.conversation_id,
            "conversation_summary": self.conversation_summary,
            "active_entities": self.active_entities,
            "active_topics": self.active_topics,
            "recent_questions": self.recent_questions,
            "recent_answers": self.recent_answers,
            "active_research_sessions": self.active_research_sessions,
            "updated_at": self.updated_at,
        }


@dataclass
class LongTermUserMemoryRecord:
    memory_id: str
    user_id: str
    category: str  # preference, fact, research_interest
    key: str
    value: str
    confidence: float = 1.0
    created_at: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())


@dataclass
class WebKnowledgeCacheRecord:
    cache_key: str
    url: str
    title: str
    snippet: str
    content_hash: str
    fetched_at: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())
    expires_at: Optional[str] = None
