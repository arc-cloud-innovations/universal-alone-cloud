"""Question analysis schemas for Stone Research Core 1.0 (Section 7)."""
from typing import List, Optional
from pydantic import BaseModel, Field


class QuestionAnalysis(BaseModel):
    intent: str = "general_knowledge"
    topic: str
    requires_web: bool = False
    freshness: str = "static"  # "static", "recent", "current", "real_time"
    depth: str = "standard"    # "quick", "standard", "deep"
    language: str = "en"
    entities: List[str] = Field(default_factory=list)
    temporal_anchor: Optional[str] = None
    sub_questions: List[str] = Field(default_factory=list)
    normalized_question: Optional[str] = None

    @property
    def requires_web_search(self) -> bool:
        return self.requires_web

    @property
    def freshness_requirement(self) -> str:
        return self.freshness

    @property
    def research_depth(self) -> str:
        return self.depth

    @research_depth.setter
    def research_depth(self, value: str) -> None:
        self.depth = value

