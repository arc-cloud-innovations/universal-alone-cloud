"""Evidence and claim schemas for Stone Research Core 1.0 (Sections 18, 19, 21)."""
from typing import Optional, List, Dict, Any
from pydantic import BaseModel, Field
import uuid


class EvidenceItem(BaseModel):
    evidence_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    source_id: str
    passage_id: Optional[str] = None
    claim: str
    support_type: str = "direct"  # "direct", "indirect", "context", "opinion", "uncertain"
    confidence: float = 0.8
    published_at: Optional[str] = None
    excerpt: Optional[str] = None

    @property
    def snippet(self) -> str:
        return self.excerpt or self.claim



class ClaimNode(BaseModel):
    claim_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    text: str
    evidence_ids: List[str] = Field(default_factory=list)
    confidence_level: str = "supported"  # "well_supported", "supported", "mixed_evidence", "limited_evidence", "unverified"


class Contradiction(BaseModel):
    contradiction_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    topic: str
    conflict: bool = True
    claim_a: str
    source_a_id: str
    claim_b: str
    source_b_id: str
    resolution: str = "needs_more_research"  # "resolved_by_recency", "resolved_by_authority", "unresolved"
    details: Optional[str] = None
