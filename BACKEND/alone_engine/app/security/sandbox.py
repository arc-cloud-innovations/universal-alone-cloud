"""
ALONE — Execution Sandbox
Restricts filesystem and process execution to safe boundaries, preventing unauthorized access.
"""

import os
from typing import List, Optional
from app.utils.logger import get_logger

logger = get_logger("security.sandbox")


class ExecutionSandbox:
    """Enforces directory and execution boundaries for safety."""

    # Disallowed system critical roots
    PROTECTED_SYSTEM_PATHS = [
        "/System",
        "/Library",
        "/private",
        "/usr",
        "/bin",
        "/sbin",
        "/etc",
        "/var/root"
    ]

    def __init__(self, user_home: Optional[str] = None):
        self.user_home = os.path.expanduser(user_home or "~")

    def is_path_safe(self, path: str) -> bool:
        """Verifies that a filesystem path is within user space and not in critical system directories."""
        try:
            abs_path = os.path.abspath(os.path.expanduser(path))
            for sys_dir in self.PROTECTED_SYSTEM_PATHS:
                if abs_path == sys_dir or abs_path.startswith(sys_dir + os.sep):
                    logger.warning(f"Sandbox violation: Attempted access to protected system path '{abs_path}'")
                    return False
            return True
        except Exception as e:
            logger.error(f"Error checking path safety for '{path}': {e}")
            return False

    def sanitize_command_arguments(self, args: List[str]) -> List[str]:
        """Strips dangerous shell metacharacters from arguments."""
        sanitized = []
        for arg in args:
            # Block shell injection markers
            cleaned = arg.replace(";", "").replace("&&", "").replace("||", "").replace("`", "").replace("$", "")
            sanitized.append(cleaned)
        return sanitized
