"""ALONE Model 1 — Shared Input Processor.
Validates, normalizes, sanitizes user inputs, and flags incomplete or invalid queries.
"""

import re
from typing import Dict, Any, Tuple


class InputProcessor:
    """Preprocesses and validates user input for Model 1."""

    MIN_LENGTH = 1
    MAX_LENGTH = 16384

    @classmethod
    def process(cls, raw_input: str) -> Dict[str, Any]:
        """Normalizes and validates raw user text."""
        if raw_input is None:
            return {
                "is_valid": False,
                "sanitized_text": "",
                "error": "Input cannot be None",
                "is_empty": True,
                "is_incomplete": True
            }

        text = raw_input.strip()

        # Check empty
        if len(text) < cls.MIN_LENGTH:
            return {
                "is_valid": False,
                "sanitized_text": "",
                "error": "Input cannot be empty",
                "is_empty": True,
                "is_incomplete": True
            }

        # Check excessive length
        if len(text) > cls.MAX_LENGTH:
            text = text[:cls.MAX_LENGTH]

        # Normalize whitespace (replace multiple spaces/tabs with single space, retain newlines)
        sanitized = re.sub(r"[ \t]+", " ", text)
        sanitized = re.sub(r"\n{3,}", "\n\n", sanitized).strip()

        # Check if incomplete (e.g. trailing conjunctions, hanging questions)
        is_incomplete = bool(re.search(r"\b(and|or|because|if|then|when|what if|how about)\s*$", sanitized, re.IGNORECASE))

        return {
            "is_valid": True,
            "sanitized_text": sanitized,
            "char_count": len(sanitized),
            "is_incomplete": is_incomplete,
            "error": None
        }

