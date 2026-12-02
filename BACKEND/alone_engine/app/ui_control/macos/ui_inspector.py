"""
ALONE Dynamic UI Control Engine - macOS UI Inspector
Assembles the semantic UI tree and state for native macOS applications.
"""

from typing import Dict, Any, List
from app.ui_control.action_primitives import UIElement
from app.ui_control.macos.accessibility import MacOSAccessibility
from app.ui_control.macos.screen_observer import MacOSScreenObserver
from app.utils.logger import get_logger

logger = get_logger("ui_control.macos.inspector")


class MacOSUIInspector:
    """Inspects frontmost native application UI tree and metadata."""

    @classmethod
    def inspect(cls) -> Dict[str, Any]:
        app_name = MacOSAccessibility.get_frontmost_app()
        window_title = MacOSAccessibility.get_window_title(app_name)
        elements = MacOSAccessibility.inspect_ui_tree(app_name)
        window_bounds = MacOSScreenObserver.get_active_window_bounds(app_name)

        logger.debug(f"Inspected native app '{app_name}': {len(elements)} elements discovered.")

        return {
            "app_name": app_name,
            "window_title": window_title,
            "elements": elements,
            "window_bounds": window_bounds,
            "is_browser": app_name.lower() in ["google chrome", "chrome", "safari", "brave", "edge", "arc", "firefox"]
        }
