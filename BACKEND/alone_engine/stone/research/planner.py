"""STONE 1.0 Research Planner.
Coordinates decomposition, search planning, and iteration strategy.
"""

from dataclasses import dataclass, field
from typing import List, Optional
from stone.search.query_understanding import QueryUnderstander, QueryAnalysis
from stone.search.search_planner import SearchPlanner, SearchPlan
from stone.research.decomposer import QuestionDecomposer


@dataclass
class ResearchPlan:
    analysis: QueryAnalysis
    subquestions: List[str] = field(default_factory=list)
    search_plan: Optional[SearchPlan] = None
    target_iterations: int = 2
    mode: str = "deep"


class ResearchPlanner:
    """Plans research workflow, subquestions, and multi-turn search schedules."""

    def __init__(self):
        self.understander = QueryUnderstander()
        self.decomposer = QuestionDecomposer()
        self.search_planner = SearchPlanner()

    def plan(self, query: str, mode: str = "deep") -> ResearchPlan:
        analysis = self.understander.analyze(query, requested_mode=mode)
        subquestions = self.decomposer.decompose(analysis)

        if mode == "fast":
            iterations = 1
            max_budget = 2
        elif mode == "exhaustive":
            iterations = 3
            max_budget = 10
        else:  # deep
            iterations = 2
            max_budget = 6

        search_plan = self.search_planner.plan(
            query=query,
            subquestions=subquestions,
            mode=mode,
            max_budget=max_budget,
        )

        return ResearchPlan(
            analysis=analysis,
            subquestions=subquestions,
            search_plan=search_plan,
            target_iterations=iterations,
            mode=mode,
        )
