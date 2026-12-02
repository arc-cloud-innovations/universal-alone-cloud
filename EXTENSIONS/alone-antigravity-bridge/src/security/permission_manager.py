"""4-tier permission classification and approval enforcement."""

import re
from enum import Enum
from typing import Iterable, Tuple


class PermissionTier(str, Enum):
    LOW = "LOW"
    MEDIUM = "MEDIUM"
    HIGH = "HIGH"
    CRITICAL = "CRITICAL"


_CRITICAL_PATTERNS = (
    r"\bdelete\s+(?:the\s+)?(?:github\s+)?(?:repo|repository)\b",
    r"\bdrop\s+(?:database|table|schema)\b",
    r"\brm\s+-rf\b",
    r"\brevoke\s+(?:org|organization|account|security)\b",
)

_HIGH_PATTERNS = (
    r"\b\.github/workflows\b",
    r"\bvercel\s+--prod\b",
    r"\bdeploy(?:ment)?\s+(?:config|settings)\b",
    r"\bgit\s+push\s+--force\b",
)

_MEDIUM_PATTERNS = (
    r"\b(modify|edit|update|create|delete|remove|write)\b",
    r"\bbranch\b",
    r"\btest\b",
    r"\bcommit\b",
)


class SecurityPermissionManager:
    """Classifies operations into LOW/MEDIUM/HIGH/CRITICAL and enforces explicit user approval."""

    @staticmethod
    def classify_operation(description: str) -> Tuple[PermissionTier, bool]:
        text = (description or "").lower()
        for pat in _CRITICAL_PATTERNS:
            if re.search(pat, text):
                return PermissionTier.CRITICAL, True
        for pat in _HIGH_PATTERNS:
            if re.search(pat, text):
                return PermissionTier.HIGH, True
        for pat in _MEDIUM_PATTERNS:
            if re.search(pat, text):
                return PermissionTier.MEDIUM, False
        return PermissionTier.LOW, False

    @staticmethod
    def authorize_repository(requested_repo: str, allowed_repos: Iterable[str]) -> bool:
        target = (requested_repo or "").strip().lower()
        if not target:
            return False
        return target in {r.strip().lower() for r in allowed_repos if r and r.strip()}
