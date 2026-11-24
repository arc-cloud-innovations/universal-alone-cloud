"""STONE 1.0 Query Generation Module.
Generates structured, multi-angle search queries tailored for precision and recall.
"""

from typing import List, Optional
from stone.search.query_understanding import QueryAnalysis, TimeFrame, QueryIntent


class QueryGenerator:
    """Produces targeted search queries for the Stone research planner."""

    def generate(self, analysis: QueryAnalysis, subquestions: Optional[List[str]] = None) -> List[str]:
        queries: List[str] = []

        base_topic = analysis.topic
        temporal_suffix = f" {analysis.timeframe_spec}" if analysis.timeframe_spec else ""

        # Primary query
        primary = f"{base_topic}{temporal_suffix}".strip()
        queries.append(primary)

        # Entity-specific queries
        for entity in analysis.entities:
            if entity.lower() not in base_topic.lower():
                queries.append(f"{entity} {base_topic}{temporal_suffix}".strip())

        # Subquestion queries
        if subquestions:
            for subq in subquestions:
                # Clean subquestion to search query
                clean_subq = subq.rstrip("?").strip()
                queries.append(clean_subq)

        # Mode-based queries
        if analysis.intent == QueryIntent.RESEARCH:
            queries.append(f"{base_topic} technical overview developments{temporal_suffix}".strip())
            queries.append(f"{base_topic} architecture limitations challenges".strip())
        elif analysis.intent == QueryIntent.COMPARATIVE:
            queries.append(f"{base_topic} comparison benchmark metrics".strip())
        elif analysis.intent == QueryIntent.FACTUAL:
            queries.append(f"{base_topic} official report data".strip())

        # Deduplicate preserving order
        seen = set()
        deduped = []
        for q in queries:
            norm = q.lower()
            if norm not in seen and len(norm) > 2:
                seen.add(norm)
                deduped.append(q)

        return deduped
