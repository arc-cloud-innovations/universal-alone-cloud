"""
ALONE Dynamic UI Control Engine - macOS UI Agent
Coordinates Level 1 (native), Level 2 (accessibility), and Level 3 (fallback) control.
"""

from typing import Dict, Any, List, Optional
from app.ui_control.action_primitives import UIElement, ElementBounds
from app.ui_control.macos.accessibility import MacOSAccessibility
from app.ui_control.macos.keyboard import MacOSKeyboard
from app.ui_control.macos.mouse import MacOSMouse
from app.ui_control.macos.ui_inspector import MacOSUIInspector
from app.utils.logger import get_logger

logger = get_logger("ui_control.macos.agent")


class MacOSUIAgent:
    """Automates native macOS applications using the 3-level hierarchy."""

    @classmethod
    def observe(cls) -> Dict[str, Any]:
        return MacOSUIInspector.inspect()

    @classmethod
    def click_element(cls, element: UIElement, app_name: Optional[str] = None) -> bool:
        """Clicks an element using Level 2 (accessibility semantic click) -> Level 3 (bounds click)."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        
        # Level 2: Accessibility semantic click
        if element.name:
            if MacOSAccessibility.click_element_by_semantic(target_app, element.name, role=element.role):
                logger.info(f"Level 2 Accessibility click succeeded on '{element.name}'")
                return True

        # Level 3: Mouse bounds click fallback
        if element.bounds and element.bounds.width > 0 and element.bounds.height > 0:
            logger.info(f"Level 3 Mouse click fallback on bounds for '{element.name}'")
            return MacOSMouse.click_bounds(element.bounds)

        # Level 3 generic Enter/Space fallback if focused
        if element.focused:
            return MacOSKeyboard.press_key("space", app_name=target_app)

        return False

    @classmethod
    def focus_element(cls, element: UIElement, app_name: Optional[str] = None) -> bool:
        """Focuses a UI element."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        if element.role in ["textbox", "textarea", "searchfield"]:
            return MacOSAccessibility.focus_text_field(target_app, element.name or None)
        return False

    @classmethod
    def type_into_element(cls, text: str, element: Optional[UIElement] = None, app_name: Optional[str] = None) -> bool:
        """Types text into an element."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        if element and not element.focused:
            cls.focus_element(element, target_app)
        return MacOSKeyboard.type_text(text, app_name=target_app)

    @classmethod
    def press_key(cls, key: str, modifiers: Optional[List[str]] = None, app_name: Optional[str] = None) -> bool:
        """Sends a keystroke (enter, tab, escape, etc.)."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        return MacOSKeyboard.press_key(key, modifiers=modifiers, app_name=target_app)

    @classmethod
    def scroll(cls, direction: str = "down", app_name: Optional[str] = None) -> bool:
        """Scrolls the active window up or down."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        key = "pagedown" if direction.lower() in ["down", "next"] else "pageup"
        return MacOSKeyboard.press_key(key, app_name=target_app)
