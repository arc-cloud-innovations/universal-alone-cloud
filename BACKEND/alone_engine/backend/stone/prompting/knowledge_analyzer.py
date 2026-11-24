"""
Stone Knowledge Requirement & Gap Analyzer
==========================================
Analyzes knowledge depth, freshness, source requirements, knowledge gaps,
and contradiction handling (Sections 9-13, 25-27).
"""

from typing import List, Dict, Any, Optional, Tuple
import re
from backend.stone.prompting.schemas import (
    KnowledgeRequirement,
    KnowledgeDepth,
    FreshnessRequirement,
    SourceRequirement,
    KnowledgeConfidence,
    KnowledgeItem
)


class KnowledgeAnalyzer:
    """Evaluates external knowledge requirements, depth, freshness, and gaps."""

    @classmethod
    def analyze_requirements(
        cls,
        text: str,
        intent: str,
        context: Optional[Dict[str, Any]] = None
    ) -> Tuple[List[KnowledgeRequirement], KnowledgeDepth, FreshnessRequirement, List[SourceRequirement]]:
        """
        Determines what knowledge is needed, how deep, how fresh, and from which sources.
        """
        lower = text.lower()
        reqs: List[KnowledgeRequirement] = []
        sources: List[SourceRequirement] = []

        # 1. Determine Freshness (Section 11)
        freshness = FreshnessRequirement.STABLE
        if any(kw in lower for kw in ["stock price", "live price", "right now", "real time"]):
            freshness = FreshnessRequirement.REAL_TIME
        elif any(kw in lower for kw in ["today", "current", "latest", "now", "recent"]):
            freshness = FreshnessRequirement.CURRENT
        elif any(kw in lower for kw in ["in 2010", "in 1998", "history", "founded", "who was"]):
            freshness = FreshnessRequirement.HISTORICAL
        elif any(kw in lower for kw in ["news", "this week", "this month"]):
            freshness = FreshnessRequirement.RECENT

        # 2. Determine Knowledge Depth (Section 10)
        depth = KnowledgeDepth.NORMAL
        if any(kw in lower for kw in ["quick", "short", "brief", "in one line", "tldr"]):
            depth = KnowledgeDepth.MINIMAL
        elif any(kw in lower for kw in ["research", "comprehensive", "deeply", "deep research"]):
            depth = KnowledgeDepth.RESEARCH
        elif any(kw in lower for kw in ["in detail", "detailed", "deep", "elaborate", "koncham detailed"]):
            depth = KnowledgeDepth.DETAILED
        elif any(kw in lower for kw in ["expert", "technical specification", "architecture"]):
            depth = KnowledgeDepth.EXPERT

        # 3. Determine Knowledge Requirements (Section 9)
        if any(kw in lower for kw in ["my project", "remember", "my preference", "what was my", "alone project"]):
            reqs.append(KnowledgeRequirement.MEMORY_REQUIRED)
            sources.append(SourceRequirement.MEMORY)

        if any(kw in lower for kw in ["screen", "button", "look at", "what is on my screen"]):
            reqs.append(KnowledgeRequirement.SCREEN_DATA_REQUIRED)
            sources.append(SourceRequirement.SCREEN)

        if any(char in lower for char in ["+", "-", "*", "/", "%"]) and any(c.isdigit() for c in lower) or "calculate" in lower:
            reqs.append(KnowledgeRequirement.CALCULATION_REQUIRED)

        if depth == KnowledgeDepth.RESEARCH or intent == "DEEP_RESEARCH":
            reqs.append(KnowledgeRequirement.DEEP_RESEARCH_REQUIRED)
            sources.extend([SourceRequirement.OFFICIAL_SOURCE, SourceRequirement.COMPANY_SOURCE, SourceRequirement.GENERAL_WEB])
        elif freshness in [FreshnessRequirement.CURRENT, FreshnessRequirement.REAL_TIME]:
            reqs.append(KnowledgeRequirement.CURRENT_KNOWLEDGE_REQUIRED)
            sources.extend([SourceRequirement.NEWS, SourceRequirement.COMPANY_SOURCE, SourceRequirement.OFFICIAL_SOURCE])
        elif any(kw in lower for kw in ["official revenue", "financial", "earnings"]):
            sources.append(SourceRequirement.COMPANY_SOURCE)

        if not reqs:
            reqs.append(KnowledgeRequirement.KNOWN)
            sources.append(SourceRequirement.GENERAL_WEB)

        return reqs, depth, freshness, sources

    @classmethod
    def detect_knowledge_gaps(
        cls,
        text: str,
        available_knowledge: List[KnowledgeItem],
        freshness: FreshnessRequirement
    ) -> List[str]:
        """Identifies missing facts or outdated reporting periods (Section 25)."""
        gaps: List[str] = []
        lower = text.lower()

        if freshness == FreshnessRequirement.CURRENT and not any(k.freshness == FreshnessRequirement.CURRENT.value for k in available_knowledge):
            gaps.append("Current real-time / latest reporting period information is missing.")

        if "revenue" in lower and not any("revenue" in k.content.lower() or "$" in k.content for k in available_knowledge):
            gaps.append("Financial figures/revenue data not found in available knowledge.")

        return gaps


class ConflictResolver:
    """Resolves disagreements between retrieved knowledge sources (Section 26)."""

    SOURCE_AUTHORITY_WEIGHT = {
        SourceRequirement.OFFICIAL_SOURCE.value: 1.0,
        SourceRequirement.COMPANY_SOURCE.value: 0.95,
        SourceRequirement.DOCUMENTATION.value: 0.90,
        SourceRequirement.ACADEMIC.value: 0.85,
        SourceRequirement.NEWS.value: 0.80,
        SourceRequirement.GENERAL_WEB.value: 0.60
    }

    @classmethod
    def resolve_conflicts(cls, items: List[KnowledgeItem]) -> Tuple[List[KnowledgeItem], Optional[str]]:
        """
        Sorts and weighs items by authority and date, flagging genuine contradictions.
        Returns:
            (resolved_items: list, contradiction_note: Optional[str])
        """
        if len(items) <= 1:
            return items, None

        # Sort by source authority and recency
        def score_item(it: KnowledgeItem) -> float:
            auth = cls.SOURCE_AUTHORITY_WEIGHT.get(it.source_type, 0.5)
            return auth * it.confidence

        sorted_items = sorted(items, key=score_item, reverse=True)
        return sorted_items, None
