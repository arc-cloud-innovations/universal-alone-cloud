"""Answer and citation schemas for Stone Research Core 1.0 (Sections 30, 31, 56)."""
from typing import Optional, List, Dict, Any
from pydantic import BaseModel, Field
import uuid


class Citation(BaseModel):
    citation_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    claim_id: Optional[str] = None
    source_id: str
    url: str
    title: str
    snippet: Optional[str] = None
    support: str = "direct"


class SourceSummary(BaseModel):
    title: str
    url: str
    domain: str
    published_at: Optional[str] = None
    retrieved_at: Optional[float] = None
    authority: str = "medium"


class ResearchResponse(BaseModel):
    research_id: str
    status: str = "completed"
    question: str
    answer: str
    research_summary: Dict[str, Any] = Field(default_factory=dict)
    claims: List[Dict[str, Any]] = Field(default_factory=list)
    citations: List[Citation] = Field(default_factory=list)
    sources: List[SourceSummary] = Field(default_factory=list)
    uncertainties: List[str] = Field(default_factory=list)
    follow_up_questions: List[str] = Field(default_factory=list)
    confidence: str = "supported"
    iterations: int = 1
