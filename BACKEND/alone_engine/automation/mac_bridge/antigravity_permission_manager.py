"""
ALONE — Antigravity Permission Manager.
Enforces execution boundaries, protects production configurations,
and gates destructive operations (e.g. file deletion, destructive terminal commands, git pushes).
"""

import os
import re
from typing import Dict, List, Optional


class AntigravityPermissionManager:
    """Evaluates proposed actions against security policies."""

    BLOCKED_PATTERNS = [
        r"rm\s+-rf\s+[/~]",
        r"git\s+push\s+--force",
        r"mkfs",
        r"dd\s+if=",
        r"chmod\s+-R\s+777",
    ]

    APPROVAL_REQUIRED_ACTIONS = [
        "DELETE_FILE",
        "EXECUTE_DESTRUCTIVE_COMMAND",
        "GIT_PUSH",
        "DEPENDENCY_UPGRADE",
        "PRODUCTION_DEPLOY",
    ]

    def __init__(self, require_approval_by_default: bool = True):
        self.require_approval = require_approval_by_default

    def is_safe_command(self, cmd: str) -> bool:
        for pattern in self.BLOCKED_PATTERNS:
            if re.search(pattern, cmd):
                return False
        return True

    def requires_approval_for_action(self, action_type: str, details: str = "") -> bool:
        if action_type.upper() in self.APPROVAL_REQUIRED_ACTIONS:
            return True
        for pattern in self.BLOCKED_PATTERNS:
            if re.search(pattern, details):
                return True
        return False
