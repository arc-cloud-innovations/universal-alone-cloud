"""
ALONE — Security Policy
Master security policy declarations, risk tier definitions, and constraint enforcement.
"""

from typing import Set
from app.ai.schemas import ActionType, RiskLevel


class SecurityPolicy:
    """Central safety policy declarations for ALONE operating assistant."""

    HIGH_RISK_ACTIONS: Set[ActionType] = {
        ActionType.DELETE_FILE,
        ActionType.LOCK_DEVICE,
        ActionType.SLEEP_DEVICE
    }

    CONFIRMATION_REQUIRED_ACTIONS: Set[ActionType] = {
        ActionType.DELETE_FILE,
    }

    @classmethod
    def get_risk_level(cls, action_type: ActionType) -> RiskLevel:
        if action_type in cls.HIGH_RISK_ACTIONS:
            return RiskLevel.HIGH
        return RiskLevel.LOW

    @classmethod
    def requires_confirmation(cls, action_type: ActionType) -> bool:
        return action_type in cls.CONFIRMATION_REQUIRED_ACTIONS
