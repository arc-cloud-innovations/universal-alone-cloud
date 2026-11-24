"""STONE 1.0 Hallucination and Evidence Grounding Evaluation.
Measures unsupported claims, verifies that no fabricated sources or citations exist.
"""

from typing import Dict, Any, List
from stone.evidence.claim import Claim, ClaimStatus
from stone.evidence.citation import Citation
from stone.evidence.source import Source


class HallucinationEvaluator:
    """Detects ungrounded assertions and confirms zero hallucinated source references."""

    def evaluate(
        self,
        claims: List[Claim],
        citations: List[Citation],
        retrieved_sources: Dict[str, Source],
    ) -> Dict[str, Any]:
        total_claims = len(claims)
        if total_claims == 0:
            return {
                "hallucination_rate": 0.0,
                "fabricated_sources_count": 0,
                "grounding_ratio": 1.0,
            }

        unsupported_claims = sum(1 for c in claims if c.status == ClaimStatus.UNKNOWN)
        hallucination_rate = unsupported_claims / total_claims

        # Assert no fabricated citations: every citation URL must correspond to a source in retrieved_sources
        retrieved_urls = {s.url.rstrip("/").lower() for s in retrieved_sources.values()}
        fabricated_count = 0
        for cit in citations:
            if cit.url.rstrip("/").lower() not in retrieved_urls:
                fabricated_count += 1

        grounded_claims = sum(1 for c in claims if c.status == ClaimStatus.SUPPORTED)

        return {
            "total_claims": total_claims,
            "hallucination_rate": round(hallucination_rate, 4),
            "unsupported_claims": unsupported_claims,
            "fabricated_sources_count": fabricated_count,
            "grounding_ratio": round(grounded_claims / total_claims, 4),
        }
