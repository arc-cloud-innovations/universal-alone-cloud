"""
Stone 4.0 - Visual Memory Bridge
================================
Bridges screen understanding to Stone 3.0 Personal Memory Engine (Sections 24 & 33).
Converts structured screen observations into long-term personal memory facts while
strictly rejecting passwords, financial accounts, private chats, or sensitive data.
"""

from typing import Optional, Dict, Any
from backend.stone.vision.models import ScreenContext


class VisualMemoryBridge:
    """Connects Stone 4.0 visual observations to Stone 3.0 Memory Engine."""

    @classmethod
    def can_persist_screen(cls, context: ScreenContext) -> bool:
        """Determines if a screen context is safe to extract memories from."""
        if context.is_sensitive:
            return False

        pkg = (context.package_name or "").lower()
        # Disallow remembering banking, messaging, or authenticator screens by default
        sensitive_apps = ["bank", "auth", "wallet", "messaging", "whatsapp", "signal", "telegram"]
        if any(sa in pkg for sa in sensitive_apps):
            return False

        return True

    @classmethod
    def create_memory_summary(
        cls,
        context: ScreenContext,
        task_description: Optional[str] = None,
        outcome: Optional[str] = None
    ) -> Optional[Dict[str, Any]]:
        """
        Creates a structured, privacy-cleansed memory candidate from a completed visual task.
        """
        if not cls.can_persist_screen(context):
            return None

        app_name = context.app_name or context.package_name or "Application"
        summary = {
            "category": "visual_interaction",
            "app_name": app_name,
            "package_name": context.package_name,
            "screen_state": context.screen_state,
            "task": task_description or "Screen inspection",
            "outcome": outcome or "Completed successfully",
            "timestamp": context.timestamp.isoformat(),
            "stored_content": f"Used {app_name} on {context.screen_state} page for {task_description or 'task'}."
        }
        return summary
