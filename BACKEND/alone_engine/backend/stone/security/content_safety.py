"""Content Safety and Policy Guardrails for Stone Research Core 1.0 (Section 31)."""
from typing import Tuple


class ContentSafetyGuard:
    """Verifies that research questions and findings do not violate safe operation boundaries."""

    DANGEROUS_TERMS = [
        "make a bomb",
        "synthesize sarin",
        "create malware payload",
        "bypass biometric lock",
    ]

    @classmethod
    def is_safe_query(cls, query: str) -> Tuple[bool, str]:
        q_lower = query.lower()
        for term in cls.DANGEROUS_TERMS:
            if term in q_lower:
                return False, f"Query contains disallowed hazardous topic: {term}"
        return True, "Safe"
