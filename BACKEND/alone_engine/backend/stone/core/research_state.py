"""Research state tracking for iterative research loops (Section 9)."""
from typing import List, Dict, Any, Optional, Set
from pydantic import BaseModel, Field
import time
import uuid

from backend.stone.schemas.question import QuestionAnalysis
from backend.stone.schemas.search import SearchResult
from backend.stone.schemas.source import ResearchSource
from backend.stone.schemas.evidence import EvidenceItem, Contradiction, ClaimNode
from backend.stone.schemas.answer import Citation


class ResearchState(BaseModel):
    research_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    conversation_id: str = "default"
    user_question: str
    normalized_question: str = ""
    intent: str = "general_knowledge"
    entities: List[str] = Field(default_factory=list)
    research_depth: str = "standard"  # "quick", "standard", "deep"
    freshness_requirement: str = "static"

    # Execution tracking
    generated_queries: List[str] = Field(default_factory=list)
    completed_queries: List[str] = Field(default_factory=list)
    search_results: List[SearchResult] = Field(default_factory=list)
    sources: List[ResearchSource] = Field(default_factory=list)
    evidence: List[EvidenceItem] = Field(default_factory=list)
    claims: List[ClaimNode] = Field(default_factory=list)
    contradictions: List[Contradiction] = Field(default_factory=list)
    research_gaps: List[str] = Field(default_factory=list)

    visited_urls: Set[str] = Field(default_factory=set)
    failed_urls: Set[str] = Field(default_factory=set)

    iteration: int = 1
    status: str = "planning"  # "planning", "searching", "analyzing", "synthesizing", "completed", "failed"
    confidence: str = "supported"
    final_answer: str = ""
    citations: List[Citation] = Field(default_factory=list)

    created_at: float = Field(default_factory=time.time)
    updated_at: float = Field(default_factory=time.time)

    def add_evidence(self, items: List[EvidenceItem]) -> None:
        self.evidence.extend(items)
        self.updated_at = time.time()

    def add_source(self, source: ResearchSource) -> None:
        self.sources.append(source)
        self.visited_urls.add(source.url)
        self.updated_at = time.time()

    def record_failed_url(self, url: str) -> None:
        self.failed_urls.add(url)
        self.updated_at = time.time()

    @property
    def is_complete(self) -> bool:
        return self.status == "completed"
