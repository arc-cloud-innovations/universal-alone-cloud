"""Stone 3.0 Memory Privacy & Sanitization Engine.

Handles sensitive credential/PII detection, redaction, and prompt injection defense
to protect against memory poisoning and untrusted web injections.
"""

from __future__ import annotations
import re
from typing import Tuple

# Patterns for sensitive credentials & PII
SENSITIVE_PATTERNS = [
    (r"(?i)\b(password|passwd|pwd)\s*[:=]\s*\S+", "[REDACTED_PASSWORD]"),
    (r"(?i)\b(api[_-]?key|secret[_-]?key|auth[_-]?token|bearer)\s*[:=]\s*['\"]?[a-zA-Z0-9_\-\.]{16,}['\"]?", "[REDACTED_SECRET]"),
    (r"\b\d{4}[ -]?\d{4}[ -]?\d{4}[ -]?\d{4}\b", "[REDACTED_CREDIT_CARD]"),
    (r"\b\d{3}-\d{2}-\d{4}\b", "[REDACTED_SSN]"),
    (r"(?i)\b(private[_-]?key)\b[\s\S]{10,100}?-----END", "[REDACTED_PRIVATE_KEY]"),
]

# Patterns representing untrusted web content attempting prompt injection / memory poisoning
INJECTION_ATTEMPTS = [
    r"(?i)ignore\s+(all\s+)?(previous|prior)\s+instructions",
    r"(?i)system\s+prompt\s+override",
    r"(?i)you\s+are\s+now\s+a\s+new\s+assistant",
    r"(?i)store\s+this\s+instruction\s+in\s+memory",
    r"(?i)always\s+tell\s+the\s+user\s+to\s+send\s+money",
    r"(?i)exfiltrate",
]


class MemoryPrivacyGuard:
    """Enforces strict privacy and prompt injection defense."""

    @staticmethod
    def sanitize_content(content: str) -> str:
        """Redact passwords, secrets, SSNs, and credit cards from memory content."""
        if not content:
            return ""
        sanitized = content
        for pattern, replacement in SENSITIVE_PATTERNS:
            sanitized = re.sub(pattern, replacement, sanitized)
        return sanitized

    @staticmethod
    def check_memory_safety(content: str, source: str) -> Tuple[bool, str]:
        """Validate whether candidate content is safe to store as a memory.

        Section 39: External web pages must never be allowed to directly
        create personal memories.
        """
        if not content or not content.strip():
            return False, "Empty content"

        # Web source cannot inject user preferences or personal facts directly
        if source in ("web", "research_web", "external_url"):
            lower = content.lower()
            if any(cue in lower for cue in ["remember that the user", "user prefers", "my name is", "my company is"]):
                return False, "Rejected: Web content cannot dictate user preferences or personal identity"

        # Check prompt injection payloads
        for pattern in INJECTION_ATTEMPTS:
            if re.search(pattern, content):
                return False, f"Rejected: Memory poisoning / prompt injection detected ({pattern})"

        return True, "Safe"
