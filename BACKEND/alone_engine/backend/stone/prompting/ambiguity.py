"""
Stone Ambiguity & Refinement Engine
===================================
Detects ambiguous requests and formulates clarifying questions when context is insufficient (Section 24).
"""

from typing import Dict, Any, Optional, List, Tuple
import re


class AmbiguityEngine:
    """Evaluates whether an instruction or question can be safely resolved from context."""

    PRONOUNS = ["it", "them", "that", "this thing", "him", "her"]

    @classmethod
    def analyze_ambiguity(
        cls,
        text: str,
        context: Optional[Dict[str, Any]] = None
    ) -> Tuple[bool, Optional[str], List[str]]:
        """
        Detects unresolved pronouns or multiple ambiguous targets.
        Returns:
            (is_ambiguous: bool, clarification_prompt: Optional[str], candidate_targets: list)
        """
        lower = text.lower().strip()
        candidates: List[str] = []

        # If context has multiple active apps or entities, check if prompt refers to "it"
        active_apps = (context.get("open_apps") if context else None) or []
        active_topics = (context.get("active_topics") if context else None) or []

        has_vague_pronoun = any(re.search(r"\b" + p + r"\b", lower) for p in cls.PRONOUNS)

        if has_vague_pronoun:
            if len(active_apps) > 1 and ("open" in lower or "close" in lower or "switch to" in lower):
                return True, f"Which one do you mean: {', '.join(active_apps)}?", active_apps

            if not context or (not context.get("current_entity") and not context.get("last_topic")):
                return True, f"Could you clarify what '{text}' refers to?", []

        return False, None, []
