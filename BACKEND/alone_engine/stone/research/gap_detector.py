"""STONE 1.0 Knowledge Gap Engine.
Detects missing, uncertain, or conflicting research facets and formulates targeted follow-up queries.
"""

from dataclasses import dataclass
from typing import List, Dict, Set
from stone.evidence.claim import Claim, ClaimStatus
from stone.research.planner import ResearchPlan


@dataclass
class KnowledgeGap:
    subquestion: str
    reason: str  # missing_coverage, low_confidence, contradictory_claims
    suggested_query: str


class GapDetector:
    """Evaluates coverage of research subquestions and produces gap-filling search queries."""

    def detect_gaps(
        self,
        plan: ResearchPlan,
        claims: List[Claim],
        executed_queries: Set[str],
    ) -> List[KnowledgeGap]:
        gaps: List[KnowledgeGap] = []
        topic = plan.analysis.topic

        # Assess each subquestion for supporting claims
        for subq in plan.subquestions:
            subq_lower = subq.lower()
            matching_claims = [
                c for c in claims
                if any(w in c.statement.lower() for w in subq_lower.split() if len(w) > 4)
            ]

            supported = [c for c in matching_claims if c.status == ClaimStatus.SUPPORTED]
            conflicts = [c for c in matching_claims if c.status == ClaimStatus.CONFLICTING]

            if not matching_claims:
                clean_query = f"{topic} {subq.rstrip('?')}"
                if clean_query.lower() not in executed_queries:
                    gaps.append(
                        KnowledgeGap(
                            subquestion=subq,
                            reason="missing_coverage",
                            suggested_query=clean_query,
                        )
                    )
            elif conflicts:
                clarification_query = f"{topic} verified data resolution {subq.rstrip('?')}"
                if clarification_query.lower() not in executed_queries:
                    gaps.append(
                        KnowledgeGap(
                            subquestion=subq,
                            reason="contradictory_claims",
                            suggested_query=clarification_query,
                        )
                    )
            elif not supported:
                deepen_query = f"{topic} official facts {subq.rstrip('?')}"
                if deepen_query.lower() not in executed_queries:
                    gaps.append(
                        KnowledgeGap(
                            subquestion=subq,
                            reason="low_confidence",
                            suggested_query=deepen_query,
                        )
                    )

        return gaps
