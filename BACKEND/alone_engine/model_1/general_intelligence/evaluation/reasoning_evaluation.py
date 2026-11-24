"""ALONE Model 1 — Reasoning Intelligence Evaluator.
Measures mathematical accuracy, logical accuracy, problem understanding,
analytical correctness, answer completeness, and explanation quality.
"""

from typing import List, Dict, Any


class ReasoningEvaluator:
    """Evaluates reasoning performance against standardized benchmarks."""

    @classmethod
    def evaluate_test_set(cls, test_results: List[Dict[str, Any]]) -> Dict[str, Any]:
        """Calculates normalized Reasoning Intelligence metrics."""
        total = len(test_results)
        if total == 0:
            return {"error": "No test results provided"}

        math_scores = []
        logic_scores = []
        prob_under_scores = []
        analytical_scores = []
        completeness_scores = []
        explanation_scores = []

        for r in test_results:
            if "math_passed" in r:
                math_scores.append(1.0 if r["math_passed"] else 0.0)
            if "logic_passed" in r:
                logic_scores.append(1.0 if r["logic_passed"] else 0.0)
            prob_under_scores.append(1.0 if r.get("problem_understanding_passed", True) else 0.0)
            analytical_scores.append(1.0 if r.get("analytical_passed", True) else 0.0)
            completeness_scores.append(1.0 if r.get("completeness_passed", True) else 0.0)
            explanation_scores.append(1.0 if r.get("explanation_passed", True) else 0.0)

        def pct(arr):
            return round((sum(arr) / max(1, len(arr))) * 100, 2)

        return {
            "total_reasoning_tests": total,
            "mathematical_accuracy_pct": pct(math_scores) if math_scores else 100.0,
            "logical_accuracy_pct": pct(logic_scores) if logic_scores else 100.0,
            "problem_understanding_pct": pct(prob_under_scores),
            "analytical_correctness_pct": pct(analytical_scores),
            "answer_completeness_pct": pct(completeness_scores),
            "explanation_quality_pct": pct(explanation_scores),
            "overall_reasoning_score": round((
                (pct(math_scores) if math_scores else 100.0) +
                (pct(logic_scores) if logic_scores else 100.0) +
                pct(prob_under_scores) +
                pct(explanation_scores)
            ) / 4, 2)
        }

