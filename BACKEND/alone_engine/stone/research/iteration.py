"""STONE 1.0 Research State and Iteration Controller.
Tracks research memory graph and iteration termination criteria.
"""

from dataclasses import dataclass, field
from typing import List, Dict, Set
from stone.evidence.source import Source
from stone.evidence.passage import Passage
from stone.evidence.claim import Claim, ClaimStatus
from stone.evidence.evidence import Evidence
from stone.evidence.conflict import Conflict
from stone.research.gap_detector import KnowledgeGap


@dataclass
class ResearchState:
    question: str
    subquestions: List[str] = field(default_factory=list)
    executed_queries: Set[str] = field(default_factory=set)
    sources: Dict[str, Source] = field(default_factory=dict)
    passages: Dict[str, Passage] = field(default_factory=dict)
    claims: List[Claim] = field(default_factory=list)
    evidence: List[Evidence] = field(default_factory=list)
    conflicts: List[Conflict] = field(default_factory=list)
    knowledge_gaps: List[KnowledgeGap] = field(default_factory=list)
    current_iteration: int = 0
    max_iterations: int = 2
    is_complete: bool = False

    def add_source(self, source: Source):
        if source.id not in self.sources:
            self.sources[source.id] = source

    def add_passage(self, passage: Passage):
        if passage.id not in self.passages:
            self.passages[passage.id] = passage


class IterationController:
    """Evaluates whether research goals are satisfied or another cycle is required."""

    def should_continue(self, state: ResearchState) -> bool:
        if state.current_iteration >= state.max_iterations:
            return False

        # If we have no sources or evidence, must continue if budget allows
        if not state.sources or not state.claims:
            return True

        # If knowledge gaps exist and we have remaining iterations
        if state.knowledge_gaps and state.current_iteration < state.max_iterations:
            return True

        # Check coverage ratio of supported claims
        supported_count = sum(1 for c in state.claims if c.status == ClaimStatus.SUPPORTED)
        if supported_count >= 3:
            return False

        return True
