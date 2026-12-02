"""Research Quality Engine for Stone Research Core 1.1 (Section 21).

Calculates multi-dimensional internal quality metrics: coverage, evidence strength,
source diversity, recency, contradiction status, and citation integrity.
"""
from typing import Dict, Any, List, Optional
from pydantic import BaseModel, Field
from backend.stone.schemas.source import ResearchSource
from backend.stone.schemas.evidence import EvidenceItem, Contradiction
from backend.stone.schemas.answer import Citation
from backend.stone.intelligence.source_diversity import SourceDiversityAnalyzer


class ResearchQualityReport(BaseModel):
    coverage: str = "high"  # "high", "medium", "low"
    evidence: str = "strong"  # "strong", "moderate", "weak"
    freshness: str = "high"  # "high", "medium", "low"
    source_diversity: str = "good"  # "good", "moderate", "low"
    contradictions: str = "none"  # "resolved", "unresolved", "none"
    citation_completeness: str = "high"  # "high", "partial", "low"
    quality_score: float = 0.9

    def to_dict(self) -> Dict[str, Any]:
        return self.model_dump()


class ResearchQualityEngine:
    """Evaluates final answer grounding and empirical research strength."""

    @classmethod
    def evaluate_quality(
        cls,
        sources: List[Any],
        evidence_items: Optional[List[Any]] = None,
        contradictions: Optional[List[Any]] = None,
        citations: Optional[List[Any]] = None,
        requires_freshness: bool = False,
        objectives_count: int = 1,
        contradictions_count: Optional[int] = None,
        evidence: Optional[List[Any]] = None,
        **kwargs
    ) -> ResearchQualityReport:
        items = evidence_items or evidence or []
        cits = citations or []
        contras = contradictions or []
        valid_sources = [s for s in sources if getattr(s, "is_duplicate", False) is False and (not isinstance(s, dict) or not s.get("is_duplicate"))]

        # 1. Coverage
        coverage = "high" if len(items) >= 4 else ("medium" if len(items) >= 2 else "low")

        # 2. Evidence Strength
        high_auth_count = sum(1 for s in valid_sources if s.evaluation.authority == "high")
        evidence_strength = "strong" if high_auth_count >= 2 else ("moderate" if high_auth_count >= 1 or len(valid_sources) >= 2 else "weak")

        # 3. Source Diversity
        div_report = SourceDiversityAnalyzer.analyze_diversity(valid_sources)
        diversity = div_report.diversity_level

        # 4. Freshness
        fresh_count = sum(1 for s in valid_sources if s.evaluation.recency in ("fresh", "recent"))
        if requires_freshness:
            freshness = "high" if fresh_count >= 2 else ("medium" if fresh_count >= 1 else "low")
        else:
            freshness = "high"

        # 5. Contradictions
        if not contradictions:
            contradiction_status = "none"
        else:
            unresolved = [c for c in contradictions if c.conflict and c.resolution not in ("resolved_by_authority", "resolved_by_recency")]
            contradiction_status = "unresolved" if unresolved else "resolved"

        # 6. Citation Completeness
        cited_sources = {c.source_id for c in citations}
        valid_ids = {s.source_id for s in valid_sources}
        if len(cited_sources & valid_ids) >= min(len(valid_ids), 3):
            citation_completeness = "high"
        elif len(cited_sources) > 0:
            citation_completeness = "partial"
        else:
            citation_completeness = "low"

        # Aggregate score (0.0 to 1.0)
        score = 0.5
        if coverage == "high": score += 0.1
        if evidence_strength == "strong": score += 0.15
        if diversity == "good": score += 0.1
        if contradiction_status in ("none", "resolved"): score += 0.1
        if citation_completeness == "high": score += 0.05

        return ResearchQualityReport(
            coverage=coverage,
            evidence=evidence_strength,
            freshness=freshness,
            source_diversity=diversity,
            contradictions=contradiction_status,
            citation_completeness=citation_completeness,
            quality_score=round(min(score, 1.0), 2)
        )
