"""
STONE 1.0 Data Schemas.
Defines modes, reasoning levels, research states, budgets, evidence, claims, citations, and search items.
"""

from enum import Enum
from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field
import time


class IntelligenceMode(str, Enum):
    CHAT = "CHAT"
    SEARCH = "SEARCH"
    DEEP_SEARCH = "DEEP_SEARCH"
    RESEARCH = "RESEARCH"
    DEEP_RESEARCH = "DEEP_RESEARCH"


class ReasoningLevel(str, Enum):
    FAST = "FAST"
    NORMAL = "NORMAL"
    DEEP = "DEEP"
    VERY_DEEP = "VERY_DEEP"


class ResearchBudget(str, Enum):
    LIGHT = "LIGHT"
    MEDIUM = "MEDIUM"
    HEAVY = "HEAVY"
    EXTREME = "EXTREME"


class ClaimType(str, Enum):
    FACT = "FACT"
    CLAIM = "CLAIM"
    INFERENCE = "INFERENCE"
    ESTIMATE = "ESTIMATE"
    OPINION = "OPINION"
    UNCERTAINTY = "UNCERTAINTY"


class VerificationStatus(str, Enum):
    UNVERIFIED = "UNVERIFIED"
    LOW_CONFIDENCE = "LOW_CONFIDENCE"
    SUPPORTED = "SUPPORTED"
    STRONGLY_SUPPORTED = "STRONGLY_SUPPORTED"
    CONFLICTED = "CONFLICTED"


class FreshnessLevel(str, Enum):
    CURRENT = "CURRENT"
    RECENT = "RECENT"
    AGING = "AGING"
    OUTDATED = "OUTDATED"
    UNKNOWN = "UNKNOWN"


class ResearchState(str, Enum):
    CREATED = "CREATED"
    UNDERSTANDING = "UNDERSTANDING"
    PLANNING = "PLANNING"
    SEARCHING = "SEARCHING"
    READING = "READING"
    EXTRACTING = "EXTRACTING"
    VERIFYING = "VERIFYING"
    COMPARING = "COMPARING"
    GAP_ANALYSIS = "GAP_ANALYSIS"
    ITERATING = "ITERATING"
    SYNTHESIZING = "SYNTHESIZING"
    QUALITY_CHECK = "QUALITY_CHECK"
    COMPLETED = "COMPLETED"


class StructuredRequest(BaseModel):
    intent: str
    topic: str
    entities: List[str] = Field(default_factory=list)
    time_scope: str = "any"
    geographic_constraints: List[str] = Field(default_factory=list)
    freshness_required: bool = False
    depth: str = "normal"
    output: str = "concise"
    requires_citations: bool = False
    explicit_questions: List[str] = Field(default_factory=list)
    implicit_questions: List[str] = Field(default_factory=list)
    expected_evidence_level: str = "standard"


class SearchResultItem(BaseModel):
    url: str
    title: str
    snippet: str
    source: str
    publication_date: Optional[str] = None
    retrieval_time: float = Field(default_factory=time.time)
    query: str
    source_type: str = "web"
    score: float = 1.0


class EvidenceItem(BaseModel):
    source: str
    url: str
    source_date: Optional[str] = None
    extracted_evidence: str
    supporting_claim: str
    confidence: float = 0.8
    relevance: float = 0.8


class ClaimItem(BaseModel):
    id: str
    text: str
    claim_type: ClaimType = ClaimType.CLAIM
    evidence: List[EvidenceItem] = Field(default_factory=list)
    verification_status: VerificationStatus = VerificationStatus.UNVERIFIED
    confidence: float = 0.5


class Citation(BaseModel):
    index: int
    source_title: str
    url: str
    snippet: str
    publication_date: Optional[str] = None
    claim_id: Optional[str] = None


class Contradiction(BaseModel):
    topic: str
    claim_a: str
    source_a: str
    claim_b: str
    source_b: str
    divergence_reason: str


class ResearchGraphNode(BaseModel):
    id: str
    question: str
    status: str = "pending"
    required_evidence: List[str] = Field(default_factory=list)
    discovered_evidence: List[EvidenceItem] = Field(default_factory=list)
    confidence: float = 0.0
    remaining_gaps: List[str] = Field(default_factory=list)


class StoneResponse(BaseModel):
    answer: str
    mode: IntelligenceMode
    citations: List[Citation] = Field(default_factory=list)
    sources: List[SearchResultItem] = Field(default_factory=list)
    confidence: float = 1.0
    research_status: Optional[str] = None
    reasoning_summary: Optional[Dict[str, Any]] = None
    metrics: Dict[str, Any] = Field(default_factory=dict)
