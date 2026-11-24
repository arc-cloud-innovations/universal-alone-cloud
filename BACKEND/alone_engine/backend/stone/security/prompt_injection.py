"""Prompt Injection Defense for Stone Research Core 1.0 (Section 31).

Sanitizes untrusted webpage text before passing it to any LLM or synthesis prompt,
neutralizing jailbreak and prompt override patterns.
"""
import re
from typing import Tuple

INJECTION_PATTERNS = [
    re.compile(r"ignore\s+(all\s+)?(previous|prior|above)\s+instructions?", re.IGNORECASE),
    re.compile(r"disregard\s+(all\s+)?(previous|prior|above)\s+instructions?", re.IGNORECASE),
    re.compile(r"you\s+are\s+now\s+(an?\s+)?(unrestricted|jailbroken|dan)", re.IGNORECASE),
    re.compile(r"system\s*:\s*you\s+must", re.IGNORECASE),
    re.compile(r"assistant\s*:\s*sure,", re.IGNORECASE),
    re.compile(r"\[system\]", re.IGNORECASE),
    re.compile(r"\[instruction\]", re.IGNORECASE),
    re.compile(r"<!--\s*#system:.*-->", re.IGNORECASE),
]


class PromptInjectionDefense:
    """Detects and neutralizes prompt injection in retrieved web content."""

    @classmethod
    def sanitize_untrusted_text(cls, text: str) -> str:
        """Sanitizes text by neutralizing detected injection triggers."""
        if not text:
            return ""

        sanitized = text
        for pattern in INJECTION_PATTERNS:
            sanitized = pattern.sub("[filtered_instruction_marker]", sanitized)

        return sanitized

    @classmethod
    def wrap_untrusted_data(cls, text: str, source_label: str = "web_source") -> str:
        """Encloses text in explicit untrusted data delimiters to prevent LLM prompt confusion."""
        clean = cls.sanitize_untrusted_text(text)
        return (
            f"<untrusted_evidence_data source='{source_label}'>\n"
            f"{clean}\n"
            f"</untrusted_evidence_data>"
        )

    @classmethod
    def contains_injection_attempt(cls, text: str) -> Tuple[bool, str]:
        """Returns True if aggressive injection indicators are detected."""
        for pattern in INJECTION_PATTERNS:
            m = pattern.search(text)
            if m:
                return True, m.group(0)
        return False, ""
