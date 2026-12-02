"""Research state and plan schemas for Stone Research Core 1.0 (Sections 9, 10, 22)."""
from typing import Optional, List, Dict, Any
from pydantic import BaseModel, Field
import time
import uuid


class ResearchObjective(BaseModel):
    objective_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    description: str
    is_fulfilled: bool = False
    evidence_count: int = 0


class ResearchPlan(BaseModel):
    plan_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    objectives: List[ResearchObjective] = Field(default_factory=list)
    initial_queries: List[str] = Field(default_factory=list)
    depth: str = "standard"


class ResearchGapAnalysis(BaseModel):
    status: str = "complete"  # "complete", "partially_complete", "missing_information", "conflicting_information", "insufficient_sources"
    missing_aspects: List[str] = Field(default_factory=list)
    suggested_queries: List[str] = Field(default_factory=list)
    requires_further_search: bool = False

    @property
    def is_sufficient(self) -> bool:
        return not self.requires_further_search
