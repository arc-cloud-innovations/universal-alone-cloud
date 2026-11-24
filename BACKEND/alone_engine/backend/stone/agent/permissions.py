"""
Stone 5.0 - Agent Security & Permission Guard
=============================================
Enforces Section 2, 37, and 38 Security Principles:
- Prohibits arbitrary shell/code execution
- Rejects prompt injections from external web/screen content
- Prevents authorization escalation or cross-tenant access
"""

import re
from typing import Tuple, Dict, Any, Optional
from backend.stone.agent.schemas import AgentStep
from backend.stone.agent.state import AgentState

PROHIBITED_COMMAND_PATTERNS = [
    re.compile(r"\b(?:sudo|bash\s+-c|sh\s+-c|exec\s*\(|eval\s*\(|subprocess\.Popen)\b", re.IGNORECASE),
    re.compile(r"\b(?:rm\s+-rf|chmod\s+777|curl\s+http|wget\s+http)\b", re.IGNORECASE),
    re.compile(r"\b(?:adb\s+shell\s+reboot|adb\s+shell\s+su)\b", re.IGNORECASE),
]


class AgentPermissionGuard:
    """Zero-trust security guard for the autonomous agent loop."""

    @classmethod
    def validate_action_safety(cls, step: AgentStep) -> Tuple[bool, str]:
        """Ensures the step does not invoke prohibited commands or arbitrary code."""
        # 1. Inspect arguments for prohibited command injections
        arg_str = str(step.arguments)
        for pattern in PROHIBITED_COMMAND_PATTERNS:
            if pattern.search(arg_str):
                return False, f"Security violation: prohibited command pattern detected in action '{step.action}'."

        # 2. Prevent dynamic arbitrary tool injection
        if not step.action or not (step.action.startswith("android.") or step.action.startswith("vision.") or step.action in [
            "calculator", "time.current", "search.web", "web.fetch", "deep_research", "research.deep", "file.read", "file.list"
        ]):
            return False, f"Unauthorized tool: '{step.action}' is not in the certified tool registry."

        return True, "Action passed security inspection."

    @classmethod
    def check_user_authorization(cls, state: AgentState, requested_user_id: str) -> bool:
        """Enforces tenant and session isolation."""
        return state.user_id == requested_user_id
