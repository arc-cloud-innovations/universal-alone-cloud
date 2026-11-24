"""STONE 1.0 Factuality Evaluation Module.
Measures claim verification support rate, unsupported claim frequency, and conflict metrics.
"""

from typing import Dict, Any, List
from stone.evidence.claim import Claim, ClaimStatus
from stone.evidence.conflict import Conflict


class FactualityEvaluator:
    """Evaluates factual grounding and claim verification integrity."""

    def evaluate_claims(self, claims: List[Claim], conflicts: List[Conflict]) -> Dict[str, Any]:
        total = len(claims)
        if total == 0:
            return {
                "total_claims": 0,
                "supported_rate": 0.0,
                "unsupported_rate": 0.0,
                "uncertain_rate": 0.0,
                "conflicts_count": len(conflicts),
            }

        supported = sum(1 for c in claims if c.status == ClaimStatus.SUPPORTED)
        uncertain = sum(1 for c in claims if c.status == ClaimStatus.UNCERTAIN)
        conflicting = sum(1 for c in claims if c.status == ClaimStatus.CONFLICTING)
        unknown = sum(1 for c in claims if c.status in (ClaimStatus.UNKNOWN, ClaimStatus.UNVERIFIED))

        return {
            "total_claims": total,
            "supported_rate": round(supported / total, 4),
            "unsupported_rate": round(unknown / total, 4),
            "uncertain_rate": round(uncertain / total, 4),
            "conflicting_rate": round(conflicting / total, 4),
            "conflicts_count": len(conflicts),
        }
