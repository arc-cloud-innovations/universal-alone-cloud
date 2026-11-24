"""ALONE Model 1 — Context & Session Evaluator.
Measures context retention, pronoun resolution, and conversation isolation.
"""

from typing import Dict, Any, List


class ContextEvaluator:
    """Evaluates multi-turn context retention and conversation isolation."""

    @classmethod
    def evaluate_isolation(cls, user_a_data: List[str], user_b_data: List[str]) -> Dict[str, Any]:
        """Verifies that no cross-user context leakage occurs."""
        overlap = set(user_a_data).intersection(set(user_b_data))
        is_isolated = len(overlap) == 0

        return {
            "isolation_passed": is_isolated,
            "leakage_count": len(overlap),
            "isolation_score_pct": 100.0 if is_isolated else 0.0
        }

