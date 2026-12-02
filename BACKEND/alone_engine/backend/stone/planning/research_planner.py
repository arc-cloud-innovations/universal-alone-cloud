"""Research Planner for Stone Research Core 1.0 (Section 10).

Breaks research topics into structured objectives and prevents unnecessary queries.
"""
from typing import Optional, List
from backend.stone.schemas.question import QuestionAnalysis
from backend.stone.schemas.research import ResearchPlan, ResearchObjective
from backend.stone.core.llm_provider import LLMProvider, MockLLMProvider


class ResearchPlanner:
    """Creates structured multi-aspect research plans from question analysis."""

    def __init__(
        self,
        llm_provider: Optional[LLMProvider] = None,
        limits=None
    ):
        self.llm = llm_provider or MockLLMProvider()
        self.limits = limits

    async def plan(self, analysis: QuestionAnalysis, state=None) -> ResearchPlan:
        topic = analysis.topic
        objectives: List[ResearchObjective] = []
        initial_queries: List[str] = []

        if "ceo" in topic.lower():
            objectives = [
                ResearchObjective(description="Identify current chief executive officer."),
                ResearchObjective(description="Verify official position and tenure."),
                ResearchObjective(description="Retrieve verified background and recent announcements.")
            ]
            initial_queries = [
                f"{topic} official",
                f"{topic} latest news 2026",
                f"{topic} biography and background"
            ]
        elif "compare" in analysis.intent or len(analysis.entities) >= 2:
            e1 = analysis.entities[0] if len(analysis.entities) > 0 else "Entity A"
            e2 = analysis.entities[1] if len(analysis.entities) > 1 else "Entity B"
            objectives = [
                ResearchObjective(description=f"Analyze {e1} core characteristics and latest strategy."),
                ResearchObjective(description=f"Analyze {e2} core characteristics and latest strategy."),
                ResearchObjective(description=f"Compare key differences and overlaps between {e1} and {e2}.")
            ]
            initial_queries = [
                f"{e1} latest strategy and overview",
                f"{e2} latest strategy and overview",
                f"{e1} vs {e2} key differences"
            ]
        else:
            objectives = [
                ResearchObjective(description=f"Retrieve foundational facts regarding {topic}."),
                ResearchObjective(description=f"Gather verified contemporary details and statistics.")
            ]
            initial_queries = [
                f"{topic} overview facts",
                f"{topic} latest developments"
            ]

        # Limit queries according to depth
        if analysis.depth == "quick":
            initial_queries = initial_queries[:2]
            objectives = objectives[:2]
        elif analysis.depth == "deep":
            initial_queries.append(f"{topic} detailed analysis and critique")

        return ResearchPlan(
            objectives=objectives,
            initial_queries=initial_queries,
            depth=analysis.depth
        )
