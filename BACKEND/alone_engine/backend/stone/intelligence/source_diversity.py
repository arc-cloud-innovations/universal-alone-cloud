"""Source Diversity Analyzer for Stone Research Core 1.1 (Section 14).

Monitors source distribution across official, academic, news, and primary domains
to prevent echo-chamber syndication bias.
"""
from typing import Dict, List, Any
from backend.stone.schemas.source import ResearchSource


class SourceDiversityReport:
    def __init__(
        self,
        category_counts: Dict[str, int],
        diversity_level: str,
        is_diverse: bool,
        recommendations: List[str]
    ):
        self.category_counts = category_counts
        self.diversity_level = diversity_level  # "low", "moderate", "good"
        self.is_diverse = is_diverse
        self.recommendations = recommendations

    def to_dict(self) -> Dict[str, Any]:
        return {
            "category_counts": self.category_counts,
            "diversity_level": self.diversity_level,
            "is_diverse": self.is_diverse,
            "recommendations": self.recommendations,
        }


class SourceDiversityAnalyzer:
    """Analyzes whether retrieved sources represent balanced, independent viewpoints."""

    @classmethod
    def analyze_diversity(cls, sources: List[ResearchSource]) -> SourceDiversityReport:
        valid_sources = [s for s in sources if not s.is_duplicate]
        if not valid_sources:
            return SourceDiversityReport(
                category_counts={},
                diversity_level="low",
                is_diverse=False,
                recommendations=["Retrieve primary or official sources."],
            )

        counts: Dict[str, int] = {}
        for s in valid_sources:
            cat = s.evaluation.category or "secondary"
            counts[cat] = counts.get(cat, 0) + 1

        num_categories = len(counts)
        recommendations: List[str] = []

        if "official" not in counts and "academic" not in counts:
            recommendations.append("Lacks first-party or official confirmation; prioritize primary documentation.")

        if len(valid_sources) >= 3 and num_categories == 1:
            recommendations.append("All sources come from the same category; broaden to independent analysis.")

        diversity_level = "good" if num_categories >= 3 else ("moderate" if num_categories == 2 else "low")
        is_diverse = diversity_level in ("good", "moderate")

        return SourceDiversityReport(
            category_counts=counts,
            diversity_level=diversity_level,
            is_diverse=is_diverse,
            recommendations=recommendations,
        )
