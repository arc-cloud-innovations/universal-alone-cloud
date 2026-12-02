"""Stone 3.0 Memory Classifier.

Section 7:
Classifies candidate memory content into memory types and categories
with confidence and initial category assignment.
"""

from __future__ import annotations
import re
from typing import Tuple
from .models import MemoryCategory, MemoryType


class MemoryClassifier:
    """Classifies memory candidates into appropriate types and categories."""

    @staticmethod
    def classify(content: str) -> Tuple[str, str, float]:
        """Returns (memory_type, memory_category, confidence)."""
        lower = content.lower()

        # 1. Preferences & Communication style
        if any(w in lower for w in [
            "prefer", "preference", "i like", "i prefer", "always give me",
            "format as", "single complete prompt", "short answers", "concise"
        ]):
            if any(w in lower for w in ["short answer", "concise", "single complete prompt", "bullet", "detailed"]):
                return MemoryType.PREFERENCE.value, MemoryCategory.COMMUNICATION.value, 0.95
            return MemoryType.PREFERENCE.value, MemoryCategory.PREFERENCE.value, 0.90

        # 2. Company & Business
        if any(w in lower for w in ["company is", "company called", "organization is", "firm called", "work at"]):
            return MemoryType.SEMANTIC.value, MemoryCategory.COMPANY.value, 0.95

        # 3. Project details
        if any(w in lower for w in [
            "building", "project is", "working on project", "repo", "architecture of alone",
            "core of alone", "intelligence core"
        ]):
            return MemoryType.PROJECT.value, MemoryCategory.PROJECT.value, 0.90

        # 4. Identity & Personal facts
        if any(w in lower for w in ["my name is", "i am an", "i live in", "i am located"]):
            return MemoryType.SEMANTIC.value, MemoryCategory.IDENTITY.value, 0.95

        # 5. Technology preferences / stack
        if any(w in lower for w in ["stack is", "use python", "use kotlin", "use flutter", "use postgres"]):
            return MemoryType.SEMANTIC.value, MemoryCategory.TECHNOLOGY.value, 0.85

        # 6. Temporary states (login screen, debugging, current button)
        if any(w in lower for w in ["currently working on", "right now looking at", "testing right now"]):
            return MemoryType.EPISODIC.value, MemoryCategory.TEMPORARY.value, 0.70

        # 7. Goals
        if any(w in lower for w in ["goal is", "aiming to", "objective is", "plan to release"]):
            return MemoryType.SEMANTIC.value, MemoryCategory.GOAL.value, 0.85

        # 8. Research findings
        if any(w in lower for w in ["research found", "findings:", "study showed", "discovered that"]):
            return MemoryType.RESEARCH.value, MemoryCategory.RESEARCH.value, 0.85

        return MemoryType.SEMANTIC.value, MemoryCategory.GENERAL.value, 0.75
