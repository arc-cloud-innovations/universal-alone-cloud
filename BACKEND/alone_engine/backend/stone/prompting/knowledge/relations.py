"""
Stone Knowledge Graph - Relations, Facts, and Claims
====================================================
Defines Entity-Attribute-Value (EAV) triples and fact management (Section 14).
"""

from typing import Dict, Any, Optional
from datetime import datetime, timezone
from pydantic import BaseModel, Field
import uuid


class EntityRelation(BaseModel):
    """Subject - Predicate - Object relationship triple."""
    relation_id: str = Field(default_factory=lambda: f"rel_{uuid.uuid4().hex[:8]}")
    subject: str
    predicate: str  # e.g. "CEO", "FOUNDED", "PRODUCTS", "HEADQUARTERS"
    target: str
    source: Optional[str] = "internal_knowledge"
    confidence: float = 0.95
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class Fact(BaseModel):
    """Verified factual statement with provenance."""
    fact_id: str = Field(default_factory=lambda: f"fact_{uuid.uuid4().hex[:8]}")
    entity: str
    attribute: str
    value: Any
    source: Optional[str] = None
    is_current: bool = True
    confidence: float = 0.95
    updated_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
