"""
ALONE — Keyboard & Mouse Automation
Low-level input synthesis for keyboard shortcuts, typing, and mouse interactions.
"""

import time
import subprocess
from typing import List, Optional
from app.utils.logger import get_logger

logger = get_logger("ui_control.keyboard_mouse")


class KeyboardMouseController:
    """Dispatches native keyboard and mouse input events."""

    @staticmethod
    def type_text(text: str):
        """Types string into currently focused control."""
        # Escape double quotes and backslashes for AppleScript
        safe_text = text.replace('\\', '\\\\').replace('"', '\\"')
        script = f'tell application "System Events" to keystroke "{safe_text}"'
        subprocess.run(["osascript", "-e", script], check=False)

    @staticmethod
    def press_key(key: str, modifiers: Optional[List[str]] = None):
        """Sends a key with optional modifier flags (e.g. COMMAND, SHIFT, OPTION, CONTROL)."""
        mod_str = ""
        if modifiers:
            clauses = [f"{m.lower()} down" for m in modifiers]
            mod_str = " using {" + ", ".join(clauses) + "}"

        if key.upper() in ("RETURN", "ENTER"):
            script = f'tell application "System Events" to key code 36{mod_str}'
        elif key.upper() == "ESCAPE":
            script = f'tell application "System Events" to key code 53{mod_str}'
        elif key.upper() == "SPACE":
            script = f'tell application "System Events" to key code 49{mod_str}'
        elif key.upper() == "TAB":
            script = f'tell application "System Events" to key code 48{mod_str}'
        else:
            script = f'tell application "System Events" to keystroke "{key}"{mod_str}'

        subprocess.run(["osascript", "-e", script], check=False)

    @staticmethod
    def click_coordinate(x: float, y: float):
        """Clicks at specific screen coordinates (fallback only when semantic accessibility unavailable)."""
        try:
            # Using PyAutoGUI or CGEvent if available
            from Quartz.CoreGraphics import CGEventCreateMouseEvent, CGEventPost, kCGEventMouseMoved, kCGEventLeftMouseDown, kCGEventLeftMouseUp, kCGHIDEventTap, CGPoint
            pt = CGPoint(x, y)
            evt_down = CGEventCreateMouseEvent(None, kCGEventLeftMouseDown, pt, 0)
            evt_up = CGEventCreateMouseEvent(None, kCGEventLeftMouseUp, pt, 0)
            CGEventPost(kCGHIDEventTap, evt_down)
            time.sleep(0.05)
            CGEventPost(kCGHIDEventTap, evt_up)
        except Exception as e:
            logger.debug(f"Native CGEvent click fallback error: {e}")
