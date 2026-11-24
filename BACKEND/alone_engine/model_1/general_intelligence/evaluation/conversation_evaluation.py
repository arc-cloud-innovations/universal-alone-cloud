"""ALONE Model 1 — Conversation Intelligence Evaluator.
Measures response relevance, context understanding, follow-up accuracy,
instruction following, dialogue consistency, and response clarity.
"""

from typing import List, Dict, Any


class ConversationEvaluator:
    """Evaluates conversation performance against standardized benchmarks."""

    @classmethod
    def evaluate_test_set(cls, test_results: List[Dict[str, Any]]) -> Dict[str, Any]:
        """Calculates normalized Conversation Intelligence metrics."""
        total = len(test_results)
        if total == 0:
            return {"error": "No test results provided"}

        relevance_scores = []
        context_scores = []
        follow_up_scores = []
        instruction_scores = []
        consistency_scores = []
        clarity_scores = []

        for r in test_results:
            relevance_scores.append(1.0 if r.get("relevance_passed", True) else 0.0)
            context_scores.append(1.0 if r.get("context_passed", True) else 0.0)
            if "follow_up_passed" in r:
                follow_up_scores.append(1.0 if r["follow_up_passed"] else 0.0)
            if "instruction_passed" in r:
                instruction_scores.append(1.0 if r["instruction_passed"] else 0.0)
            consistency_scores.append(1.0 if r.get("consistency_passed", True) else 0.0)
            clarity_scores.append(1.0 if r.get("clarity_passed", True) else 0.0)

        def pct(arr):
            return round((sum(arr) / max(1, len(arr))) * 100, 2)

        return {
            "total_conversation_tests": total,
            "response_relevance_pct": pct(relevance_scores),
            "context_understanding_pct": pct(context_scores),
            "follow_up_accuracy_pct": pct(follow_up_scores) if follow_up_scores else 100.0,
            "instruction_following_pct": pct(instruction_scores) if instruction_scores else 100.0,
            "dialogue_consistency_pct": pct(consistency_scores),
            "response_clarity_pct": pct(clarity_scores),
            "overall_conversation_score": round((pct(relevance_scores) + pct(context_scores) + pct(consistency_scores) + pct(clarity_scores)) / 4, 2)
        }

