"""Stone 3.0 Memory Hybrid Ranking Engine.

Section 11:
Computes composite ranking score over candidate memories combining:
- Vector semantic similarity (0.0 to 1.0)
- Keyword overlap ratio (0.0 to 1.0)
- Importance score (0.0 to 1.0)
- Confidence score (0.0 to 1.0)
- Recency boost
- Project/Entity exact match boost
"""

from __future__ import annotations
import math
from datetime import datetime, timezone
from typing import Dict, List, Optional
from .models import Memory


class MemoryRanker:
    """Ranks memories using hybrid multi-factor scoring."""

    @staticmethod
    def compute_composite_score(
        memory: Memory,
        query: str,
        vector_sim: float = 0.0,
        keyword_sim: float = 0.0,
        active_project_id: Optional[str] = None,
    ) -> float:
        query_lower = query.lower()
        content_lower = memory.content.lower()

        # 1. Base semantic / lexical relevance
        # If vector_sim is available, weight it with keyword_sim
        if vector_sim > 0.0:
            relevance = (0.6 * vector_sim) + (0.4 * keyword_sim)
        else:
            relevance = keyword_sim

        # 2. Exact word / entity match bonus
        entity_bonus = 0.0
        query_words = set(w for w in query_lower.split() if len(w) > 2)
        if query_words:
            matched_words = sum(1 for w in query_words if w in content_lower)
            if matched_words > 0:
                entity_bonus = 0.15 * (matched_words / len(query_words))

        # 3. Project match bonus
        project_bonus = 0.0
        if active_project_id and memory.project_id:
            if active_project_id.lower() == memory.project_id.lower():
                project_bonus = 0.20

        # 4. Importance & Confidence weighting
        importance_weight = 0.15 * memory.importance
        confidence_weight = 0.10 * memory.confidence

        # 5. Recency boost (decays over 30 days)
        now = datetime.now(timezone.utc)
        created_at = memory.created_at or now
        age_days = (now - created_at).total_seconds() / 86400.0
        recency_bonus = 0.05 / (1.0 + (age_days / 30.0))

        # Total composite score
        total_score = (
            (0.40 * relevance)
            + entity_bonus
            + project_bonus
            + importance_weight
            + confidence_weight
            + recency_bonus
        )
        return total_score

    @classmethod
    def rank_memories(
        cls,
        memories: List[Memory],
        query: str,
        vector_scores: Dict[str, float],
        keyword_scores: Dict[str, float],
        active_project_id: Optional[str] = None,
        limit: int = 10,
    ) -> List[Memory]:
        """Rank and return top memories."""
        scored = []
        for mem in memories:
            v_sim = vector_scores.get(mem.id, 0.0)
            k_sim = keyword_scores.get(mem.id, 0.0)
            score = cls.compute_composite_score(
                memory=mem,
                query=query,
                vector_sim=v_sim,
                keyword_sim=k_sim,
                active_project_id=active_project_id,
            )
            scored.append((score, mem))

        # Sort descending
        scored.sort(key=lambda x: x[0], reverse=True)
        return [mem for _, mem in scored[:limit]]
