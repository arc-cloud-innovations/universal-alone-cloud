"""Search result schemas for Stone Research Core 1.0 (Section 12)."""
from typing import Optional, Dict, Any
from pydantic import BaseModel, Field


class SearchResult(BaseModel):
    title: str
    url: str
    snippet: str
    domain: str
    published_at: Optional[str] = None
    source_provider: str = "google"
    rank: int = 1
    metadata: Dict[str, Any] = Field(default_factory=dict)
