"""
ALONE — Action Validator
Validates proposed actions against strict safety constraints, permissions, and risk models.
"""

from typing import Tuple, Optional
from app.ai.schemas import PrimitiveAction, RiskLevel, ActionType
from app.core.capability_manager import CapabilityManager
from app.core.tool_registry import ToolRegistry
from app.security.audit import SecurityAuditor, AuditEvent
from app.utils.logger import get_logger

logger = get_logger("security.validator")


class ActionValidator:
    """Enforces safety validation before any primitive action is dispatched to a device agent."""

    FORBIDDEN_TARGETS = {
        "/etc", "/usr", "/bin", "/sbin", "/System", "/Library",
        "rm -rf /", "mkfs", "dd if=", ":(){ :|:& };:"
    }

    def __init__(self):
        self.capability_manager = CapabilityManager.get_instance()
        self.tool_registry = ToolRegistry.get_instance()
        self.auditor = SecurityAuditor.get_instance()

    def validate_action(self, action: PrimitiveAction, device_id: str = "macbook-01") -> Tuple[bool, str, RiskLevel, bool]:
        """
        Validates an action.
        Returns: (is_allowed, reason, risk_level, requires_confirmation)
        """
        act_type = action.type
        target = (action.target or "").strip()

        # 1. Check for dangerous target strings
        for forbidden in self.FORBIDDEN_TARGETS:
            if forbidden in target:
                logger.error(f"Security violation: Action target contains forbidden path '{forbidden}'")
                self.auditor.log_event(AuditEvent(
                    action_type=act_type.value,
                    target=target,
                    risk_level="CRITICAL",
                    security_decision="DENY",
                    error="Forbidden path violation"
                ))
                return False, f"Target '{target}' violates protected system safety boundary.", RiskLevel.CRITICAL, False

        # 2. Check tool registry definition
        tool_def = self.tool_registry.get_tool(act_type.value)
        if not tool_def:
            logger.warning(f"Unregistered action primitive attempted: {act_type.value}")
            return False, f"Action primitive '{act_type.value}' is not registered.", RiskLevel.HIGH, False

        # 3. Check device capability
        if not self.capability_manager.has_capability(tool_def.required_capability, device_id):
            logger.warning(f"Device {device_id} lacks required capability '{tool_def.required_capability}'")
            return False, f"Device lacks required capability: {tool_def.required_capability}", tool_def.risk_level, False

        # 4. Determine confirmation requirement
        requires_conf = tool_def.requires_confirmation or tool_def.risk_level == RiskLevel.HIGH

        self.auditor.log_event(AuditEvent(
            action_type=act_type.value,
            target=target,
            risk_level=tool_def.risk_level.value,
            requires_confirmation=requires_conf,
            security_decision="REQUIRE_CONFIRMATION" if requires_conf else "ALLOW"
        ))

        return True, "Action passed security validation.", tool_def.risk_level, requires_conf
