"""
Stone Final Answer Validator
============================
Enforces Section 39: Final Answer Validation prior to presentation.
"""

from typing import Dict, Any, Optional, Tuple, List
from backend.stone.prompting.quality import ResponseQualityChecker, ResponseOverlapDetector


class FinalAnswerValidator:
    """Checks completeness, instruction compliance, and verification guarantees."""

    @classmethod
    def validate(
        cls,
        user_request: str,
        generated_response: str,
        context: Optional[Dict[str, Any]] = None,
        constraints: Optional[Dict[str, Any]] = None
    ) -> Tuple[bool, float, List[str]]:
        return ResponseQualityChecker.validate_response(
            user_request=user_request,
            response_text=generated_response,
            context=context,
            constraints=constraints
        )
