"""
ALONE Context Analyzer
======================
Extracts, structures, and synthesizes environmental, UI, device, and conversational context
for Mistral reasoning without guessing.
"""

from typing import Dict, Any, Optional
from system_context import get_active_system_context, check_all_permissions
from app.utils.logger import get_logger

logger = get_logger("ai.context_analyzer")


class ContextAnalyzer:
    """Synthesizes active OS, UI, device, and task state for the AI Brain."""

    def __init__(self):
        pass

    def get_consolidated_context(self, active_task: Optional[str] = None) -> Dict[str, Any]:
        """Gathers full live context across device, windows, and permissions."""
        sys_ctx = get_active_system_context()
        perms = check_all_permissions()

        return {
            "device": {
                "platform": "macOS",
                "device_name": "Local Mac",
                "is_online": True
            },
            "active_environment": {
                "active_application": sys_ctx.get("active_app", "Desktop"),
                "bundle_id": sys_ctx.get("bundle_id", ""),
                "window_title": sys_ctx.get("window_title", ""),
                "window_bounds": sys_ctx.get("window_bounds", {}),
                "is_browser": sys_ctx.get("is_browser", False),
                "is_ide": sys_ctx.get("is_ide", False),
                "screen": sys_ctx.get("screen", {})
            },
            "permissions": perms,
            "current_task": active_task or "IDLE"
        }

    def get_active_context(self, active_task: Optional[str] = None) -> Dict[str, Any]:
        """Convenience method returning flattened active context."""
        ctx = self.get_consolidated_context(active_task=active_task)
        env = ctx.get("active_environment", {})
        return {
            "active_app": env.get("active_application", "Finder"),
            "active_window": env.get("window_title", "Desktop"),
            "screen_bounds": env.get("screen", {}),
            "permissions": ctx.get("permissions", {}),
            "device_id": "macbook-01",
            "platform": "macOS",
            "active_environment": env
        }


context_analyzer = ContextAnalyzer()
