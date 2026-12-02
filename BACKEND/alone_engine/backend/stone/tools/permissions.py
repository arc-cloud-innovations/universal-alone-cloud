"""Tool Permissions & Confirmation Policy for Stone 2.0 (Sections 13, 14).

Enforces:
- Tool permission classifications (read-only, reversible, side-effect, destructive, sensitive)
- Impact classification (read, safe, side-effect, high-impact)
- Explicit user confirmation for destructive or high-impact actions
- Strict isolation: LLM cannot grant itself permissions or bypass policy
"""
from typing import Set, Dict, Any, Optional, Tuple
from backend.stone.tools.schemas import ToolPermissionLevel, ActionImpact
from backend.stone.tools.base import StoneTool


class ToolPermissionManager:
    """Manages authorizations and confirmation policies for tools."""

    # Default permitted levels for unprompted autonomous execution
    AUTONOMOUS_ALLOWED_LEVELS = {
        ToolPermissionLevel.READ_ONLY,
        ToolPermissionLevel.REVERSIBLE,
        ToolPermissionLevel.SIDE_EFFECT
    }

    # Levels that mandate confirmation unless explicitly pre-authorized
    CONFIRMATION_MANDATORY_LEVELS = {
        ToolPermissionLevel.DESTRUCTIVE,
        ToolPermissionLevel.SENSITIVE
    }

    def __init__(self, granted_permissions: Optional[Set[str]] = None):
        # Granted explicit capabilities e.g. {"android.destructive", "files.write"}
        self._granted_permissions: Set[str] = set(granted_permissions or [])

    def grant(self, permission: str) -> None:
        """Grants an explicit permission."""
        self._granted_permissions.add(permission)

    def revoke(self, permission: str) -> None:
        """Revokes an explicit permission."""
        self._granted_permissions.discard(permission)

    def is_permitted(self, tool: StoneTool) -> Tuple[bool, Optional[str]]:
        """Checks if a tool is permitted to run under current policies.

        Returns (is_permitted, error_reason)
        """
        # If tool requires a specific permission that is not granted
        tool_perm = f"tool:{tool.name}"
        category_perm = f"category:{tool.permission_level.value}"

        if tool.permission_level in self.CONFIRMATION_MANDATORY_LEVELS:
            if tool_perm not in self._granted_permissions and category_perm not in self._granted_permissions:
                return False, f"Tool '{tool.name}' requires explicit '{category_perm}' authorization."

        return True, None

    def requires_confirmation(self, tool: StoneTool, arguments: Dict[str, Any]) -> bool:
        """Determines if this specific tool invocation requires user confirmation."""
        # Tool explicitly flagged
        if tool.requires_confirmation:
            return True

        # Destructive or high impact
        if tool.permission_level == ToolPermissionLevel.DESTRUCTIVE:
            return True

        if tool.impact == ActionImpact.HIGH_IMPACT:
            return True

        # Check for destructive argument patterns (e.g. force delete, overwrite)
        if arguments.get("force") is True or arguments.get("destructive") is True:
            return True

        return False
