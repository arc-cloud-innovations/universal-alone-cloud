"""STONE 1.0 Search Planner.
Coordinates query generation, expansion, and execution scheduling.
"""

from dataclasses import dataclass, field
from typing import List, Optional
from stone.search.query_understanding import QueryUnderstander, QueryAnalysis
from stone.search.query_generation import QueryGenerator
from stone.search.query_expansion import QueryExpander


@dataclass
class PlannedQuery:
    query: str
    priority: int  # 1 = highest
    target_aspect: str
    rationale: str


@dataclass
class SearchPlan:
    analysis: QueryAnalysis
    planned_queries: List[PlannedQuery] = field(default_factory=list)
    max_search_budget: int = 5


class SearchPlanner:
    """Creates a structured search plan from query analysis and subtopics."""

    def __init__(self):
        self.understander = QueryUnderstander()
        self.generator = QueryGenerator()
        self.expander = QueryExpander()

    def plan(
        self,
        query: str,
        subquestions: Optional[List[str]] = None,
        mode: str = "deep",
        max_budget: Optional[int] = None,
    ) -> SearchPlan:
        analysis = self.understander.analyze(query, requested_mode=mode)

        if max_budget is None:
            if mode == "fast":
                budget = 2
            elif mode == "exhaustive":
                budget = 10
            else:
                budget = 5
        else:
            budget = max_budget

        raw_queries = self.generator.generate(analysis, subquestions=subquestions)

        planned: List[PlannedQuery] = []
        for i, q in enumerate(raw_queries[:budget]):
            aspect = "primary_evidence" if i == 0 else f"subtopic_{i}"
            priority = 1 if i == 0 else 2
            planned.append(
                PlannedQuery(
                    query=q,
                    priority=priority,
                    target_aspect=aspect,
                    rationale=f"Retrieve direct evidence for {analysis.topic}",
                )
            )

        return SearchPlan(
            analysis=analysis,
            planned_queries=planned,
            max_search_budget=budget,
        )
