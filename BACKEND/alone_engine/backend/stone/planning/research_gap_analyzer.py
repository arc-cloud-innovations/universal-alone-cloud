"""Research Gap Analyzer for Stone Research Core 1.0 (Section 22).

Analyzes whether current collected evidence adequately fulfills the user question,
or identifies missing aspects requiring an additional search iteration.
"""
from typing import Optional, List
from backend.stone.schemas.research import ResearchGapAnalysis
from backend.stone.core.research_state import ResearchState
from backend.stone.core.llm_provider import LLMProvider, MockLLMProvider


class ResearchGapAnalyzer:
    """Evaluates evidence completeness and identifies specific informational voids."""

    def __init__(self, llm_provider: Optional[LLMProvider] = None):
        self.llm = llm_provider or MockLLMProvider()

    async def analyze(self, state: ResearchState, plan=None) -> ResearchGapAnalysis:
        return await self.analyze_gaps(state)

    async def analyze_gaps(self, state: ResearchState) -> ResearchGapAnalysis:
        # If no evidence collected yet -> definitely missing information
        if not state.evidence:
            return ResearchGapAnalysis(
                status="insufficient_sources",
                missing_aspects=["Primary factual confirmation"],
                suggested_queries=[f"{state.user_question} official facts"],
                requires_further_search=True
            )

        # In quick depth, 1 iteration with any direct evidence is sufficient
        if state.research_depth == "quick" and len(state.evidence) >= 1:
            return ResearchGapAnalysis(
                status="complete",
                requires_further_search=False
            )

        # Check for contradictions
        unresolved_conflicts = [c for c in state.contradictions if c.resolution == "needs_more_research"]
        if unresolved_conflicts and state.iteration < 3:
            return ResearchGapAnalysis(
                status="conflicting_information",
                missing_aspects=[f"Resolve conflict: {unresolved_conflicts[0].topic}"],
                suggested_queries=[f"{state.user_question} clarification verification"],
                requires_further_search=True
            )

        # For standard depth, 3+ evidence items from 2+ sources is generally complete
        unique_sources = set(e.source_id for e in state.evidence)
        if len(state.evidence) >= 3 and len(unique_sources) >= 2:
            return ResearchGapAnalysis(
                status="complete",
                requires_further_search=False
            )

        # For deep depth, require more coverage if iteration < 3
        if state.research_depth == "deep" and state.iteration < 2:
            return ResearchGapAnalysis(
                status="partially_complete",
                missing_aspects=["Comparative perspectives and deeper context"],
                suggested_queries=[f"{state.user_question} in-depth analysis"],
                requires_further_search=True
            )

        return ResearchGapAnalysis(
            status="complete",
            requires_further_search=False
        )
