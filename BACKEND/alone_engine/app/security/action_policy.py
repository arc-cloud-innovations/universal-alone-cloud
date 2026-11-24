"""
ALONE Security & Policy Subsystem - Action Policy
Enforces safety verification, risk-level classification, and explicit user confirmation
for sensitive or irreversible operations across device and UI control actions.
"""

from enum import Enum
from typing import Set, List, Dict, Any, Tuple, Optional


class RiskLevel(str, Enum):
    SAFE = "SAFE"
    MODERATE = "MODERATE"
    DANGEROUS = "DANGEROUS"


class ActionPolicy:
    """Classifies risk levels and enforces safety rules for all ALONE actions and primitives."""

    # High-risk operations that ALWAYS require explicit user confirmation
    SENSITIVE_KEYWORDS: Set[str] = {
        "purchase", "buy", "pay", "order now", "checkout", "credit card", "bank",
        "delete", "remove", "erase", "trash", "rm -rf", "wipe", "format",
        "send email", "send message", "post tweet", "publish", "send sms",
        "install", "brew install", "pip install", "dmg", "pkg",
        "change password", "reset password", "security settings", "firewall",
        "keychain", "credentials", "ssh-keygen", "chmod 777"
    }

    DANGEROUS_TOOLS: Set[str] = {
        "delete_file",
        "format_disk",
        "kill_process",
        "modify_security_settings",
        "send_external_message",
        "install_software",
        "wipe_device"
    }

    DANGEROUS_TERMINAL_PATTERNS: List[str] = [
        "rm -rf",
        "rmdir",
        "mkfs",
        "dd if=",
        "shutdown",
        "reboot",
        "> /dev/sd",
        ":(){ :|:& };:",
        "chmod -R 777 /"
    ]

    @classmethod
    def evaluate_risk(cls, action_type: str, target: str = "", value: str = "", parameters: Optional[Dict[str, Any]] = None) -> Tuple[RiskLevel, str]:
        """Evaluates whether an action requires confirmation or should be blocked."""
        combined = f"{action_type} {target} {value} {str(parameters or {}) }".lower()

        # 1. Check for destructive/financial/security keywords
        for kw in cls.SENSITIVE_KEYWORDS:
            if kw in combined:
                return RiskLevel.DANGEROUS, f"Action contains sensitive operation '{kw}' requiring explicit user confirmation."

        # 2. Check terminal patterns
        if "terminal" in action_type.lower() or "command" in action_type.lower():
            for pattern in cls.DANGEROUS_TERMINAL_PATTERNS:
                if pattern in combined:
                    return RiskLevel.DANGEROUS, f"Terminal command contains destructive pattern '{pattern}'."

        return RiskLevel.SAFE, "Action passed security policy."

    @classmethod
    def get_risk_level(cls, tool_name: str, params: dict) -> RiskLevel:
        """Backward-compatible helper for tool registry checks."""
        if tool_name in cls.DANGEROUS_TOOLS:
            return RiskLevel.DANGEROUS

        if tool_name == "run_terminal":
            cmd = params.get("command", "").lower()
            for pattern in cls.DANGEROUS_TERMINAL_PATTERNS:
                if pattern in cmd:
                    return RiskLevel.DANGEROUS
            return RiskLevel.MODERATE

        risk, _ = cls.evaluate_risk(tool_name, parameters=params)
        return risk


# Backward compatibility alias
SecurityPolicy = ActionPolicy
