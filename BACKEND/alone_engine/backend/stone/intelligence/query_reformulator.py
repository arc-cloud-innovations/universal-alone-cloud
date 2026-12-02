"""Query Reformulator and Diversity Engine for Stone Research Core 1.1 (Sections 12 & 13).

Transforms contextual utterances (e.g., "its investment") into robust, entity-anchored,
categorized queries across official, recent, financial, and technical angles.
"""
from typing import List, Dict, Optional, Any
import re
from pydantic import BaseModel, Field
from backend.stone.intelligence.entity_tracker import EntityNode
from backend.stone.intelligence.topic_tracker import TopicState


class CategorizedQuery(BaseModel):
    query: str
    category: str  # "official", "recent", "financial", "technical", "news", "comparison", "definition"
    priority: int = 1


class QueryReformulator:
    """Reformulates ambiguous or pronoun-laden follow-ups into diverse research queries."""

    PRONOUN_MAP = {
        r"\bits\b": "of the entity",
        r"\bhis\b": "of the person",
        r"\bher\b": "of the person",
        r"\btheir\b": "of the organization",
        r"\bthat\b": "the subject",
    }

    @classmethod
    def reformulate(
        cls,
        user_message: str,
        active_entity: Optional[EntityNode] = None,
        topic_state: Optional[TopicState] = None,
        is_comparison: bool = False,
        comparison_entity: Optional[str] = None,
        entity: Optional[str] = None,
        topic: Optional[str] = None,
    ) -> Dict[str, Any]:
        text = user_message.strip()
        text_lower = text.lower()

        entity_name = entity or (active_entity.name if active_entity else "")
        primary_topic = topic or (topic_state.primary_topic if topic_state else entity_name)

        # 1. Clean pronoun references
        clean_text = text
        if entity_name:
            # Replace possessives: "its investment" -> "Google investment"
            clean_text = re.sub(r"\b(its|his|her|their)\s+", f"{entity_name} ", clean_text, flags=re.IGNORECASE)
            # Replace pronouns: "about him" -> "about Sundar Pichai"
            clean_text = re.sub(r"\b(him|her|them|that|it)\b", entity_name, clean_text, flags=re.IGNORECASE)

            # If user said "tell me more" or "more details"
            if any(w in text_lower for w in ("tell me more", "more details", "what else", "expand")):
                focus = topic_state.current_focus or "background overview" if topic_state else "overview"
                clean_text = f"{entity_name} {focus} detailed overview"

            # If user message does not mention the entity at all
            if entity_name.lower() not in clean_text.lower():
                clean_text = f"{entity_name} {clean_text}"

        # 2. Build Diverse Categorized Queries
        queries: List[CategorizedQuery] = []

        # Primary base query
        base_query = re.sub(r"\s+", " ", clean_text).strip()
        queries.append(CategorizedQuery(query=base_query, category="news", priority=1))

        # Check for comparison
        if is_comparison and comparison_entity:
            comp_q = f"{entity_name} vs {comparison_entity} comparison differences"
            queries.append(CategorizedQuery(query=comp_q, category="comparison", priority=1))

        # Official angle
        if entity_name:
            queries.append(CategorizedQuery(query=f"{entity_name} official announcements", category="official", priority=2))

        # Recent angle
        queries.append(CategorizedQuery(query=f"{base_query} 2026", category="recent", priority=2))

        # Financial / Investment angle
        if any(w in text_lower for w in ("invest", "money", "cost", "revenue", "spending", "acquisition", "funding")):
            queries.append(CategorizedQuery(query=f"{entity_name or base_query} capital expenditure investment", category="financial", priority=1))

        # Technical angle
        if any(w in text_lower for w in ("ai", "model", "architecture", "system", "technology", "software", "infrastructure")):
            queries.append(CategorizedQuery(query=f"{base_query} architecture technical specifications", category="technical", priority=2))

        return {
            "primary_query": base_query,
            "suggested_queries": [q.query for q in queries],
            "categorized_queries": {q.category: q.query for q in queries},
            "queries": queries,
        }

