"""ALONE Security — Centralized Approval Policy Engine."""

import re
from typing import Tuple


SENSITIVE_ACTION_TYPES = {
    "DELETE_FILE",
    "PRODUCTION_CONFIG_CHANGE",
    "PUBLISH_CHANGES",
    "GIT_PUSH",
    "PRODUCTION_DEPLOY",
    "CREDENTIAL_MODIFICATION",
    "DESTRUCTIVE_DB_OPERATION",
    "EXECUTE_DESTRUCTIVE_COMMAND",
}

SENSITIVE_COMMAND_PATTERNS = [
    (r"\brm\s+-[rf]*\b", "DELETE_FILE"),
    (r"\b(delete|remove|destroy|purge)\b", "EXECUTE_DESTRUCTIVE_COMMAND"),
    (r"\bgit\s+push\b", "GIT_PUSH"),
    (r"\bvercel\s+--prod\b", "PRODUCTION_DEPLOY"),
    (r"\bDROP\s+(TABLE|DATABASE|SCHEMA)\b", "DESTRUCTIVE_DB_OPERATION"),
    (r"\bTRUNCATE\s+TABLE\b", "DESTRUCTIVE_DB_OPERATION"),
]


def evaluate_action_policy(action_type: str, details: str = "") -> Tuple[bool, str]:
    """Returns (requires_approval, policy_rule_name)."""
    normalized = (action_type or "").upper().strip()
    if normalized in SENSITIVE_ACTION_TYPES:
        return True, f"POLICY_{normalized}"

    for pattern, rule_name in SENSITIVE_COMMAND_PATTERNS:
        if re.search(pattern, details or "", re.IGNORECASE):
            return True, f"POLICY_{rule_name}"

    return False, "POLICY_ALLOW"
