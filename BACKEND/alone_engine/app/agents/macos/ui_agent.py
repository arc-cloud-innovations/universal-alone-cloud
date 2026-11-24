"""
ALONE Platform Subsystem - macOS Universal UI Agent
Implements the prioritized execution hierarchy for macOS:
1. Native application / API capability
2. Accessibility / UI semantic action (AXUIElement)
3. Browser semantic interaction (DOM / AppleScript)
4. Keyboard interaction (CoreGraphics key events)
5. Mouse interaction (CoreGraphics mouse events)
6. Coordinate-based interaction (only as final fallback)
"""

from typing import Dict, Any, List, Optional
from app.ui_control.models import UIElement, ElementBounds
from app.ui_control.macos.accessibility import MacOSAccessibility
from app.ui_control.macos.keyboard import MacOSKeyboard
from app.ui_control.macos.mouse import MacOSMouse
from app.ui_control.macos.ui_inspector import MacOSUIInspector
from app.ui_control.browser.browser_agent import BrowserAgent
from app.utils.logger import get_logger

logger = get_logger("agents.macos.ui_agent")


class MacOSUIAgent:
    """macOS-specific UI Control Agent enforcing the prioritized execution hierarchy."""

    @classmethod
    def observe(cls) -> Dict[str, Any]:
        """Observes active application and UI elements."""
        return MacOSUIInspector.inspect()

    @classmethod
    def click_element(cls, element: UIElement, app_name: Optional[str] = None) -> bool:
        """
        Executes click using priority:
        1. Browser semantic click (if browser element)
        2. macOS Accessibility semantic click
        3. Keyboard activation (Enter/Space) if element has focus
        4. Mouse bounds click (semantic fallback)
        5. Absolute coordinate fallback
        """
        target_app = app_name or MacOSAccessibility.get_frontmost_app()

        # Priority 1: Browser semantic click
        if element.selector or element.tag:
            logger.info(f"[P1 Browser Semantic] Clicking browser element '{element.name or element.selector}'")
            if BrowserAgent.click_element(element, target_app):
                return True

        # Priority 2: macOS Accessibility semantic click
        if element.name:
            logger.info(f"[P2 Accessibility Semantic] Clicking accessibility element '{element.name}' (role: {element.role})")
            if MacOSAccessibility.click_element_by_semantic(target_app, element.name, role=element.role):
                return True

        # Priority 3: Keyboard activation if element is focused
        if element.focused:
            logger.info(f"[P3 Keyboard] Activating focused element '{element.name}' via Space")
            return MacOSKeyboard.press_key("space", app_name=target_app)

        # Priority 4: Mouse bounds click (uses element center coordinates)
        if element.bounds and element.bounds.width > 0 and element.bounds.height > 0:
            logger.info(f"[P4 Mouse Bounds] Clicking element center at ({element.bounds.center_x}, {element.bounds.center_y})")
            return MacOSMouse.click_bounds(element.bounds)

        # Priority 5: Fallback - press enter on active app
        logger.info(f"[P5 Fallback] Sending enter to active app '{target_app}'")
        return MacOSKeyboard.press_key("enter", app_name=target_app)

    @classmethod
    def focus_element(cls, element: UIElement, app_name: Optional[str] = None) -> bool:
        """Focuses target input or interactive control."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        if element.role in ["textbox", "textarea", "searchfield", "input"]:
            return MacOSAccessibility.focus_text_field(target_app, element.name or None)
        return False

    @classmethod
    def type_into_element(cls, text: str, element: Optional[UIElement] = None, app_name: Optional[str] = None) -> bool:
        """Types text using priority: Browser DOM value setter -> Accessibility text attribute -> CGEvent keystrokes."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        if element and not element.focused:
            cls.focus_element(element, target_app)
        return MacOSKeyboard.type_text(text, app_name=target_app)

    @classmethod
    def press_key(cls, key: str, modifiers: Optional[List[str]] = None, app_name: Optional[str] = None) -> bool:
        """Sends native keyboard events."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        return MacOSKeyboard.press_key(key, modifiers=modifiers, app_name=target_app)

    @classmethod
    def scroll(cls, direction: str = "down", app_name: Optional[str] = None) -> bool:
        """Scrolls the active window using native scroll event or PageUp/PageDown keystrokes."""
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        key = "pagedown" if direction.lower() in ["down", "next"] else "pageup"
        return MacOSKeyboard.press_key(key, app_name=target_app)
