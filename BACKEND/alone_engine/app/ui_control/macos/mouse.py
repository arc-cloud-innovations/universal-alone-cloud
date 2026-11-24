"""
ALONE Dynamic UI Control Engine - macOS Mouse Controller
Provides Level 3 fallback mouse interaction (clicking, hovering, scrolling).
"""

import subprocess
from typing import Optional
from app.utils.logger import get_logger
from app.ui_control.action_primitives import ElementBounds

logger = get_logger("ui_control.macos.mouse")


class MacOSMouse:
    """Safe mouse controller using CoreGraphics / AppleScript / cliklick if available."""

    @classmethod
    def click_coordinates(cls, x: float, y: float) -> bool:
        """Performs a native click at the specified screen coordinate using CoreGraphics via ctypes."""
        try:
            import ctypes
            from ctypes import c_void_p, c_int, c_double, Structure

            class CGPoint(Structure):
                _fields_ = [('x', c_double), ('y', c_double)]

            cg = ctypes.cdll.LoadLibrary('/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics')
            cg.CGEventCreateMouseEvent.argtypes = [c_void_p, c_int, CGPoint, c_int]
            cg.CGEventCreateMouseEvent.restype = c_void_p
            cg.CGEventPost.argtypes = [c_int, c_void_p]

            pt = CGPoint(float(x), float(y))
            # Move
            evt_move = cg.CGEventCreateMouseEvent(None, 5, pt, 0)
            cg.CGEventPost(0, evt_move)
            # Mouse Down (kCGEventLeftMouseDown = 1, kCGMouseButtonLeft = 0)
            evt_down = cg.CGEventCreateMouseEvent(None, 1, pt, 0)
            cg.CGEventPost(0, evt_down)
            # Mouse Up (kCGEventLeftMouseUp = 2, kCGMouseButtonLeft = 0)
            evt_up = cg.CGEventCreateMouseEvent(None, 2, pt, 0)
            cg.CGEventPost(0, evt_up)

            logger.info(f"Native mouse click posted at ({x}, {y})")
            return True
        except Exception as e:
            logger.warning(f"Error clicking coordinates ({x}, {y}): {e}")
            return False

    @classmethod
    def click_bounds(cls, bounds: ElementBounds) -> bool:
        """Clicks the center of the given element bounds."""
        center_x = bounds.x + (bounds.width / 2.0)
        center_y = bounds.y + (bounds.height / 2.0)
        return cls.click_coordinates(center_x, center_y)
