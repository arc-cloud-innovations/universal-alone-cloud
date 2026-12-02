"""ALONE Model 1 — Reasoning Answer Validation.
Verifies mathematical correctness, checks logical consistency, and ensures response completeness.
"""

from typing import Dict, Any, Optional, List
from model_1.general_intelligence.data.response_schemas import ValidationResult


class AnswerValidation:
    """Validates reasoning outputs against deterministic checks and logical axioms."""

    @classmethod
    def validate_math(cls, expected_result: Optional[float], actual_result: Optional[float], tolerance: float = 1e-4) -> bool:
        """Confirms that numerical results match within allowable float tolerance."""
        if expected_result is None or actual_result is None:
            return False
        return abs(expected_result - actual_result) <= tolerance

    @classmethod
    def validate_reasoning_result(
        cls,
        problem_category: str,
        reasoning_data: Dict[str, Any],
        generated_answer: str
    ) -> ValidationResult:
        """Performs multi-point validation across mathematical, logical, and completeness criteria."""
        warnings: List[str] = []
        math_valid = None
        logical_valid = True
        completeness = True

        # 1. Mathematical Validation
        if problem_category == "MATHEMATICAL":
            if "result" in reasoning_data:
                res_val = reasoning_data["result"]
                str_res = f"{res_val:g}" if isinstance(res_val, float) else str(res_val)
                int_val = int(res_val) if isinstance(res_val, (int, float)) and float(res_val).is_integer() else None
                comma_int = f"{int_val:,}" if int_val is not None else ""
                comma_float = f"{res_val:,}"

                if str_res in generated_answer or (comma_int and comma_int in generated_answer) or comma_float in generated_answer:
                    math_valid = True
                else:
                    warnings.append(f"Result value {res_val} was not explicitly stated in output.")
                    math_valid = False

        # 2. Logical Consistency
        if problem_category == "LOGICAL":
            if reasoning_data.get("problem_type") == "CONTRADICTION" and reasoning_data.get("is_contradictory"):
                # If problem was contradictory, verify that answer flags impossibility
                if "impossible" not in generated_answer.lower() and "cannot" not in generated_answer.lower():
                    logical_valid = False
                    warnings.append("Failed to clearly identify logical contradiction.")

        # 3. Completeness Check
        if not generated_answer or len(generated_answer.strip()) < 10:
            completeness = False
            warnings.append("Answer is too brief or empty.")

        is_overall_valid = (math_valid is not False) and logical_valid and completeness

        return ValidationResult(
            is_valid=is_overall_valid,
            mathematical_accuracy=math_valid,
            logical_consistency=logical_valid,
            completeness=completeness,
            warnings=warnings,
            details={
                "category": problem_category,
                "problem_type": reasoning_data.get("problem_type")
            }
        )
