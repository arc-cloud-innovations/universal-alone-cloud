"""STONE 1.0 Research Completeness Evaluation Module.
Measures topic decomposition breadth and subquestion coverage rates.
"""

from typing import Dict, Any, List
from stone.research.planner import ResearchPlan
from stone.evidence.claim import Claim, ClaimStatus


class ResearchEvaluator:
    """Evaluates the comprehensiveness and systematic rigor of research runs."""

    def evaluate_research(self, plan: ResearchPlan, claims: List[Claim]) -> Dict[str, float]:
        subquestions = plan.subquestions
        if not subquestions:
            return {"subquestion_coverage": 1.0, "total_subquestions": 0, "covered_subquestions": 0}

        covered = 0
        for subq in subquestions:
            subq_words = {w.lower() for w in subq.split() if len(w) > 4}
            has_claim = any(
                any(w in c.statement.lower() for w in subq_words)
                for c in claims
            )
            if has_claim:
                covered += 1

        coverage_rate = covered / len(subquestions)
        supported_rate = sum(1 for c in claims if c.status == ClaimStatus.SUPPORTED) / max(len(claims), 1)

        return {
            "total_subquestions": len(subquestions),
            "covered_subquestions": covered,
            "subquestion_coverage": round(coverage_rate, 4),
            "supported_rate": round(supported_rate, 4),
        }
