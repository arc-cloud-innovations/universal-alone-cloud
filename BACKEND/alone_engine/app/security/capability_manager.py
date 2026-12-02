from typing import List, Dict, Any, Tuple
from app.system.system_context import PermissionStatus
from app.security.permission_manager import PermissionManager
from app.security.security_policy import SecurityPolicy, RiskLevel
from app.security.confirmation import ConfirmationManager
from app.utils.logger import get_logger

logger = get_logger("security.capability_manager")


class CapabilityManager:
    """Enforces capability authorization, permission checks, and safety confirmation gates."""

    def __init__(
        self,
        permission_manager: PermissionManager,
        confirmation_manager: ConfirmationManager
    ):
        self.permission_manager = permission_manager
        self.confirmation_manager = confirmation_manager

    def validate_action(
        self,
        tool_name: str,
        required_capabilities: List[str],
        params: Dict[str, Any]
    ) -> Tuple[bool, str]:
        """Validates capability permissions and confirmation before execution."""
        # 1. Verify all required capabilities are granted
        for cap in required_capabilities:
            status = self.permission_manager.get_status(cap)
            if status != PermissionStatus.GRANTED:
                msg = f"Operation denied: Required capability '{cap}' has status '{status.value}'."
                logger.warning(msg)
                return False, msg

        # 2. Evaluate risk level and enforce confirmation for dangerous operations
        risk = SecurityPolicy.get_risk_level(tool_name, params)
        if risk == RiskLevel.DANGEROUS:
            action_desc = f"Execute tool '{tool_name}' with parameters {params}"
            confirmed = self.confirmation_manager.request_confirmation(action_desc)
            if not confirmed:
                msg = f"Operation cancelled: User declined confirmation for '{tool_name}'."
                logger.info(msg)
                return False, msg

        return True, "Authorized"
