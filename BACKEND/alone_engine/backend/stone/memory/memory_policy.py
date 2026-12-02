"""Stone Research Core 1.1 - Memory Policy.
Enforces privacy, retention, sensitivity, and isolation policies across memory tiers:
- Conversation Memory (short-term, rolling)
- Research Session Memory (session-bounded, independent)
- Long-Term User Memory (explicit consent/mechanism only)
- Web Knowledge Cache (ephemeral, cache headers/ttl)
"""

import re
from typing import Any, Dict, List, Optional
from .memory_models import MemoryScope


class MemoryPolicy:
    """Enforces strict boundaries and privacy controls for memory persistence."""

    # Patterns indicating potentially sensitive credentials or personal secrets
    SENSITIVE_PATTERNS = [
        re.compile(r"(?:api[_-]?key|secret|token|password|passwd|auth)\s*[:=]\s*['\"]?[\w\-]{8,}", re.IGNORECASE),
        re.compile(r"\b\d{3}-\d{2}-\d{4}\b"),  # SSN-like
        re.compile(r"\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14})\b"),  # Credit card-like
    ]

    MAX_CONVERSATION_TURNS_KEPT = 20
    MAX_WEB_CACHE_SIZE_BYTES = 50 * 1024 * 1024  # 50 MB
    DEFAULT_CACHE_TTL_SECONDS = 86400 * 3  # 3 days

    @classmethod
    def can_persist(cls, scope: MemoryScope, data: Dict[str, Any]) -> bool:
        """Determines whether data can be safely persisted under the given scope."""
        # Check sensitivity
        content_str = str(data)
        if cls.contains_sensitive_data(content_str):
            return False

        if scope == MemoryScope.LONG_TERM_USER:
            # Rule 4: Long-term memory requires explicit user consent / mechanism
            return data.get("explicit_consent", False) is True

        if scope == MemoryScope.WEB_CACHE:
            # Rule 2: Do not save every webpage (only cache if valid content and size within bounds)
            size = len(str(data.get("snippet", "")) + str(data.get("text", "")))
            return size < 1_000_000  # Cap individual page cache at 1MB

        if scope == MemoryScope.CONVERSATION:
            # Rule 1: Do not save conversation as permanent; bounded rolling window
            return True

        if scope == MemoryScope.RESEARCH_SESSION:
            # Rule 3: Research sessions stored independently
            return True

        return False

    @classmethod
    def contains_sensitive_data(cls, text: str) -> bool:
        """Scans text for sensitive patterns."""
        for pattern in cls.SENSITIVE_PATTERNS:
            if pattern.search(text):
                return True
        return False

    @classmethod
    def redact_sensitive(cls, text: str) -> str:
        """Redacts detected sensitive values."""
        redacted = text
        for pattern in cls.SENSITIVE_PATTERNS:
            redacted = pattern.sub("[REDACTED_SENSITIVE]", redacted)
        return redacted
