"""Adaptive Research Gap Analyzer 1.1 for Stone Research Core (Section 18).

Maps research objectives to required claims and evidence coverage, automatically
synthesizing new targeted queries for unfilled dimensions.
"""
from typing import List, Dict, Optional
from pydantic import BaseModel, Field
from backend.stone.schemas.research import ResearchGapAnalysis, ResearchPlan, ResearchObjective
from backend.stone.core.research_state import ResearchState


class ObjectiveCoverage(BaseModel):
    objective_id: str
    description: str
    status: str = "missing"  # "covered", "partial", "missing"
    supporting_evidence_count: int = 0
    suggested_query: Optional[str] = None


class AdaptiveGapAnalyzer:
    """Evaluates objective-level coverage and synthesizes targeted searches."""

    @classmethod
    def analyze_plan_gaps(
        cls,
        state: ResearchState,
        plan: ResearchPlan
    ) -> ResearchGapAnalysis:
        if not state.evidence:
            return ResearchGapAnalysis(
                status="insufficient_sources",
                missing_aspects=["Primary factual confirmation"],
                suggested_queries=[f"{state.user_question} official facts"],
                requires_further_search=True
            )

        coverages: List[ObjectiveCoverage] = []
        missing_aspects: List[str] = []
        suggested_queries: List[str] = []

        all_evidence_text = " ".join([e.claim.lower() for e in state.evidence])

        for obj in plan.objectives:
            obj_words = set(obj.description.lower().split()) - {"find", "verify", "identify", "analyze", "the", "and", "of"}
            matched_evidence = sum(1 for w in obj_words if w in all_evidence_text)
            coverage_ratio = matched_evidence / max(len(obj_words), 1)

            if coverage_ratio >= 0.6:
                coverages.append(
                    ObjectiveCoverage(
                        objective_id=obj.objective_id,
                        description=obj.description,
                        status="covered",
                        supporting_evidence_count=matched_evidence
                    )
                )
            elif coverage_ratio >= 0.25:
                coverages.append(
                    ObjectiveCoverage(
                        objective_id=obj.objective_id,
                        description=obj.description,
                        status="partial",
                        supporting_evidence_count=matched_evidence,
                        suggested_query=f"{state.user_question} {obj.description[:30]}"
                    )
                )
                missing_aspects.append(f"Partial coverage: {obj.description}")
                suggested_queries.append(f"{state.user_question} {obj.description[:30]}")
            else:
                coverages.append(
                    ObjectiveCoverage(
                        objective_id=obj.objective_id,
                        description=obj.description,
                        status="missing",
                        supporting_evidence_count=0,
                        suggested_query=f"{state.user_question} {obj.description}"
                    )
                )
                missing_aspects.append(f"Missing: {obj.description}")
                suggested_queries.append(f"{state.user_question} {obj.description}")

        uncovered = [c for c in coverages if c.status in ("missing", "partial")]

        # In quick mode, 1 covered objective is sufficient
        if state.research_depth == "quick" and len(state.evidence) >= 1:
            return ResearchGapAnalysis(status="complete", requires_further_search=False)

        if not uncovered or state.iteration >= 3:
            return ResearchGapAnalysis(status="complete", requires_further_search=False)

        return ResearchGapAnalysis(
            status="partially_complete" if state.evidence else "insufficient_sources",
            missing_aspects=missing_aspects,
            suggested_queries=suggested_queries[:3],
            requires_further_search=True
        )
