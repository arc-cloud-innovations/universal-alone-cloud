"""Uncertainty and Confidence Manager for Stone Research Core 1.0 (Section 22 & 26).

Determines overall confidence level and extracts explicit uncertainty statements.
"""
from typing import List, Tuple
from backend.stone.schemas.source import ResearchSource
from backend.stone.schemas.evidence import EvidenceItem, Contradiction


class UncertaintyManager:
    """Evaluates consensus, conflict, and source strength to determine research confidence."""

    @classmethod
    def evaluate_confidence(
        cls,
        sources: List[ResearchSource],
        evidence_items: List[EvidenceItem],
        contradictions: List[Contradiction]
    ) -> Tuple[str, List[str]]:
        """Computes confidence rating and notes any uncertainties.

        Returns (confidence_rating: str, uncertainty_notes: List[str])
        """
        uncertainties: List[str] = []
        valid_sources = [s for s in sources if not s.is_duplicate]

        if not valid_sources or not evidence_items:
            return "unverified", ["No verified public sources could be retrieved for this query."]

        # Check for active unresolved contradictions
        unresolved_conflicts = [c for c in contradictions if c.conflict and c.resolution != "resolved_by_authority"]
        if unresolved_conflicts:
            for c in unresolved_conflicts:
                uncertainties.append(f"Contradiction detected: {c.claim_a} vs {c.claim_b}")
            return "mixed_evidence", uncertainties

        high_authority_count = sum(1 for s in valid_sources if s.evaluation.authority == "high")
        medium_authority_count = sum(1 for s in valid_sources if s.evaluation.authority == "medium")

        if high_authority_count >= 2:
            return "well_supported", uncertainties

        if high_authority_count >= 1 or medium_authority_count >= 2:
            return "supported", uncertainties

        if len(valid_sources) == 1 or high_authority_count == 0:
            uncertainties.append("Findings rely on a single or lower-authority source.")
            return "limited_evidence", uncertainties

        return "supported", uncertainties
