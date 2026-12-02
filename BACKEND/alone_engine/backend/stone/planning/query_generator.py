"""Query Generator for Stone Research Core 1.0 (Section 11).

Generates specific, non-duplicative, freshness-aware search queries.
"""
from typing import List, Optional
from backend.stone.schemas.research import ResearchPlan
from backend.stone.core.research_state import ResearchState
from backend.stone.core.llm_provider import LLMProvider, MockLLMProvider


class QueryGenerator:
    """Produces targeted search queries for plan objectives and gap remediation."""

    def __init__(self, llm_provider: Optional[LLMProvider] = None):
        self.llm = llm_provider or MockLLMProvider()

    async def generate(self, plan: ResearchPlan, state: ResearchState) -> List[str]:
        # Avoid re-querying already executed queries
        completed_set = set(q.lower().strip() for q in state.completed_queries)
        candidate_queries: List[str] = []

        # 1. From initial plan if iteration 1
        if state.iteration == 1:
            for q in plan.initial_queries:
                if q.lower().strip() not in completed_set:
                    candidate_queries.append(q)

        # 2. From research gaps if later iterations
        if state.research_gaps:
            for gap in state.research_gaps:
                gap_query = f"{state.user_question} {gap}"
                if gap_query.lower().strip() not in completed_set:
                    candidate_queries.append(gap_query)

        # 3. Deduplicate
        unique_queries = list(dict.fromkeys(candidate_queries))
        return unique_queries[:5]  # Respect limits
