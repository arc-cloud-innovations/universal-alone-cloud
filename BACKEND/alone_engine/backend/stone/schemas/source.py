"""Source and passage schemas for Stone Research Core 1.0 (Section 16 & 17)."""
from typing import Optional, List, Dict, Any
from pydantic import BaseModel, Field
import time
import uuid


class SourcePassage(BaseModel):
    passage_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    source_id: str
    text: str
    heading: Optional[str] = None
    position: int = 0
    token_count: int = 0


class SourceEvaluation(BaseModel):
    authority: str = "medium"  # "high", "medium", "low"
    relevance: str = "medium"
    recency: str = "medium"
    directness: str = "direct"  # "direct", "secondary", "opinion"
    category: str = "secondary"  # "official", "reputable_news", "academic", etc.


class ResearchSource(BaseModel):
    source_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    url: str
    canonical_url: Optional[str] = None
    title: str
    domain: str
    published_at: Optional[str] = None
    retrieved_at: float = Field(default_factory=time.time)
    author: Optional[str] = None
    raw_content: str = ""
    clean_text: str = ""
    passages: List[SourcePassage] = Field(default_factory=list)
    evaluation: SourceEvaluation = Field(default_factory=SourceEvaluation)
    is_duplicate: bool = False
    duplicate_of: Optional[str] = None
