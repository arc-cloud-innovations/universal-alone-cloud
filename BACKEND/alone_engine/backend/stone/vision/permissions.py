"""
Stone 4.0 - Action Safety & Permissions Engine
==============================================
Validates actions generated from visual grounding against confidence thresholds
and risk levels (Sections 30 & 31 of Stone 4.0 Specification).
Prevents unauthorized or low-confidence actions from executing on the Android device.
"""

from typing import Tuple, Dict, Any, Optional
from backend.stone.vision.models import VisualAction, UIElement

HIGH_CONFIDENCE_THRESHOLD = 0.90
MEDIUM_CONFIDENCE_THRESHOLD = 0.70

HIGH_RISK_KEYWORDS = [
    "delete", "remove", "uninstall", "format", "clear", "pay", "buy",
    "transfer", "purchase", "send money", "confirm payment", "erase"
]


class VisionPermissionManager:
    """Evaluates safety, risk, and confidence of visually-grounded actions."""

    @classmethod
    def get_confidence_level(cls, confidence: float) -> str:
        if confidence >= HIGH_CONFIDENCE_THRESHOLD:
            return "high"
        elif confidence >= MEDIUM_CONFIDENCE_THRESHOLD:
            return "medium"
        else:
            return "low"

    @classmethod
    def evaluate_action_risk(cls, action: VisualAction, target_element: Optional[UIElement]) -> str:
        """Determines the risk tier (low, medium, high) of a proposed visual action."""
        if not target_element:
            return "high"

        target_text = ((target_element.text or "") + " " + (target_element.content_description or "")).lower()

        if any(kw in target_text for kw in HIGH_RISK_KEYWORDS):
            return "high"

        if action.action in ["input_text", "click"] and any(kw in target_text for kw in ["submit", "send", "post"]):
            return "medium"

        return "low"

    @classmethod
    def validate_action(cls, action: VisualAction, target_element: Optional[UIElement]) -> Tuple[bool, str]:
        """
        Validates if an action is safe to execute automatically.
        Returns:
            (allowed: bool, reason: str)
        """
        conf_level = cls.get_confidence_level(action.confidence)

        if conf_level == "low":
            return False, f"Action blocked: confidence {action.confidence:.2f} is below safe threshold {MEDIUM_CONFIDENCE_THRESHOLD}"

        risk = cls.evaluate_action_risk(action, target_element)
        if risk == "high":
            action.requires_confirmation = True
            return False, "Action requires explicit user confirmation: high-risk target detected."

        return True, "Action approved for execution."
