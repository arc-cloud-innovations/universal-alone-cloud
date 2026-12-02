"""Stone 3.0 Memory Importance Scoring Engine.

Section 8:
Calculates memory importance based on stability, explicit user commands,
specificity, and long-term utility.
"""

from __future__ import annotations
import re
from .models import MemoryCategory, MemorySource


class MemoryImportanceScorer:
    """Evaluates the importance score (0.0 to 1.0) of a memory candidate."""

    @staticmethod
    def calculate_importance(
        content: str,
        category: str,
        source: str = MemorySource.CONVERSATION.value,
        is_explicit: bool = False,
    ) -> float:
        content_lower = content.lower()

        # 1. Explicit user commands get highest importance
        if is_explicit or source == MemorySource.EXPLICIT_USER.value:
            return 0.95

        # Check explicit cues in content
        if re.search(r"\b(remember\s+(that|this)|never\s+forget|always\s+remember)\b", content_lower):
            return 0.95

        # 2. Stable identity & company information
        if category in (MemoryCategory.IDENTITY.value, MemoryCategory.COMPANY.value):
            return 0.90

        # 3. User preferences & communication styles
        if category in (MemoryCategory.PREFERENCE.value, MemoryCategory.COMMUNICATION.value):
            return 0.85

        # 4. Long-term projects & architectures
        if category == MemoryCategory.PROJECT.value:
            if any(term in content_lower for term in ["core", "architecture", "building", "package", "framework"]):
                return 0.90
            return 0.80

        # 5. Technology preferences
        if category == MemoryCategory.TECHNOLOGY.value:
            return 0.80

        # 6. Low importance / temporary
        if category == MemoryCategory.TEMPORARY.value:
            return 0.25

        if any(term in content_lower for term in ["currently working on", "looking at line", "temporary", "right now"]):
            return 0.30

        # Default general importance
        return 0.50
