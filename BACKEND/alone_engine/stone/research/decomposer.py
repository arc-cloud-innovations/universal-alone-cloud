"""STONE 1.0 Question Decomposition Module.
Deconstructs complex research queries into structured, cohesive subquestions.
"""

from typing import List
import re
from stone.search.query_understanding import QueryAnalysis, QueryIntent


class QuestionDecomposer:
    """Breaks down high-level user research inquiries into modular investigation facets."""

    def decompose(self, analysis: QueryAnalysis) -> List[str]:
        topic = analysis.topic
        intent = analysis.intent
        timeframe_str = f" in {analysis.timeframe_spec}" if analysis.timeframe_spec else ""

        subquestions: List[str] = []

        if intent == QueryIntent.COMPARATIVE:
            subquestions.extend([
                f"What are the core differences between the primary components of {topic}?",
                f"How do performance benchmarks and evaluation metrics compare for {topic}?",
                f"What are the specific trade-offs, strengths, and weaknesses for {topic}?",
            ])
        elif intent == QueryIntent.FACTUAL:
            subquestions.extend([
                f"What is the official definition and primary verified data for {topic}?",
                f"What are the authoritative statistics or confirmed facts regarding {topic}?",
            ])
        else:  # RESEARCH or EXPLORATORY
            subquestions.extend([
                f"What are the core principles and definition of {topic}?",
                f"What are the latest developments and technical milestones in {topic}{timeframe_str}?",
                f"What are the leading architectures, models, or implementations of {topic}?",
                f"What are the current limitations, failure modes, and open challenges facing {topic}?",
                f"What are the future directions and ongoing research benchmarks for {topic}?",
            ])

        # Entity-specific subquestions
        for entity in analysis.entities[:2]:
            subquestions.append(f"What specific role or status does {entity} have in relation to {topic}?")

        return subquestions
