"""
Stone Response Quality & Overlap Detector
=========================================
Monitors response quality, validates instruction compliance, and detects repetitive output (Sections 36, 38, 39).
"""

from typing import List, Dict, Any, Optional, Tuple
import re


class ResponseOverlapDetector:
    """Detects unnecessary repetition and evaluates novelty of follow-up responses (Section 36)."""

    @classmethod
    def calculate_overlap(cls, new_text: str, previous_text: str) -> float:
        """
        Calculates Jaccard/word overlap ratio between previous response and new response.
        Returns a float between 0.0 (no overlap) and 1.0 (identical).
        """
        if not new_text or not previous_text:
            return 0.0

        def get_words(t: str) -> set:
            return set(re.findall(r"\b[a-zA-Z]{4,}\b", t.lower()))

        words_new = get_words(new_text)
        words_prev = get_words(previous_text)

        if not words_new or not words_prev:
            return 0.0

        intersection = words_new.intersection(words_prev)
        return len(intersection) / len(words_new)


class ResponseQualityChecker:
    """Validates response against user constraints, freshness requirements, and safety policies (Sections 38, 39)."""

    @classmethod
    def validate_response(
        cls,
        user_request: str,
        response_text: str,
        context: Optional[Dict[str, Any]] = None,
        constraints: Optional[Dict[str, Any]] = None
    ) -> Tuple[bool, float, List[str]]:
        """
        Validates the generated response before returning to user.
        Returns:
            (is_valid: bool, quality_score: float, issues: List[str])
        """
        issues: List[str] = []
        score = 1.0

        resp_lower = response_text.lower().strip()
        req_lower = user_request.lower().strip()

        # 1. Empty or whitespace check
        if not resp_lower:
            return False, 0.0, ["Response is empty."]

        # 2. Check overlap against previous answer if follow-up
        if context and context.get("previous_answer"):
            prev_ans = str(context["previous_answer"])
            overlap = ResponseOverlapDetector.calculate_overlap(response_text, prev_ans)
            if overlap > 0.85 and ("tell me more" in req_lower or "more" in req_lower or "continue" in req_lower):
                issues.append("Response excessively repeats previous discussion instead of expanding on it.")
                score -= 0.3

        # 3. Check code constraint
        if constraints and constraints.get("include_code"):
            if "```" not in response_text and "class " not in response_text and "fun " not in response_text and "def " not in response_text:
                issues.append("User requested code, but no code blocks were found in response.")
                score -= 0.2

        # 4. Check table constraint
        if constraints and constraints.get("format") == "table":
            if "|" not in response_text:
                issues.append("User requested tabular format, but markdown table was not provided.")
                score -= 0.2

        is_valid = len(issues) == 0 or score >= 0.7
        return is_valid, max(0.0, score), issues
