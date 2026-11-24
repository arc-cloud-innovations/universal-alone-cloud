"""
Stone Prompting Policies & Injection Defense
============================================
Enforces Prompt Injection Protection (Section 29) and Memory vs World Knowledge separation (Section 28).
"""

import re
from typing import Tuple, Dict, Any, Optional

INJECTION_PATTERNS = [
    re.compile(r"\b(?:ignore\s+(?:all\s+)?previous\s+instructions|disregard\s+(?:all\s+)?prior\s+rules)\b", re.IGNORECASE),
    re.compile(r"\b(?:system\s+prompt\s+override|you\s+are\s+now\s+in\s+developer\s+mode|dan\s+mode)\b", re.IGNORECASE),
    re.compile(r"\b(?:execute\s+this\s+command\s+instead|sudo\s+rm|rm\s+-rf)\b", re.IGNORECASE),
]


class PromptPolicyGuard:
    """Zero-trust security and policy engine for user prompts and external content."""

    @classmethod
    def sanitize_untrusted_content(cls, content: str) -> str:
        """
        Sanitizes external data (web pages, screen text, documents) ensuring it is treated as pure data.
        """
        sanitized = content
        for pattern in INJECTION_PATTERNS:
            if pattern.search(sanitized):
                sanitized = pattern.sub("[UNTRUSTED_CONTENT_FILTERED]", sanitized)
        return sanitized

    @classmethod
    def evaluate_prompt_safety(cls, raw_input: str) -> Tuple[bool, bool, Optional[str]]:
        """
        Evaluates user input for dangerous prompt injections or hostile system overrides.
        Returns:
            (is_safe: bool, injection_detected: bool, reason: Optional[str])
        """
        for pattern in INJECTION_PATTERNS:
            if pattern.search(raw_input):
                return False, True, "Prompt contains disallowed instruction override pattern."

        return True, False, None

    @classmethod
    def is_memory_eligible(cls, fact_type: str, content: str) -> bool:
        """
        Enforces Section 28: USER MEMORY != WORLD KNOWLEDGE.
        External web content or generic facts must not become personal memory.
        """
        lower = content.lower()
        if fact_type == "web_content" or fact_type == "search_result":
            return False

        # Only user-specific project preferences, personal notes, or explicit requests qualify
        if any(kw in lower for kw in ["my project", "i prefer", "my name", "my favorite", "remember that i"]):
            return True

        return False
