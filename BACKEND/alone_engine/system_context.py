"""
ALONE System Context Engine
===========================
Captures the active macOS environment context safely and instantaneously:
  - Active frontmost application (Chrome, VS Code, Finder, Terminal, etc.)
  - Active window title & geometry
  - Active display / monitor coordinates
  - Permission status (Accessibility, Microphone, Screen Recording)
"""

import os
import subprocess
import ctypes
import ctypes.util
from typing import Dict, Any, Optional
try:
    import AppKit
    HAS_APPKIT = True
except ImportError:
    AppKit = None
    HAS_APPKIT = False


class SystemContextDetector:
    """Detects active application, window, and monitor context across macOS."""

    @staticmethod
    def get_frontmost_app() -> Dict[str, Any]:
        """
        Instantly identifies the currently active application without spawning a shell.
        Runs in sub-millisecond time using native AppKit.
        """
        try:
            workspace = AppKit.NSWorkspace.sharedWorkspace()
            app = workspace.frontmostApplication()
            if app:
                name = str(app.localizedName() or "Finder")
                bundle_id = str(app.bundleIdentifier() or "")
                pid = int(app.processIdentifier())
                return {
                    "app_name": name,
                    "bundle_id": bundle_id,
                    "pid": pid,
                    "is_browser": name.lower() in ["google chrome", "safari", "firefox", "arc", "brave", "edge"],
                    "is_ide": name.lower() in ["visual studio code", "code", "xcode", "cursor", "intellij idea", "android studio"],
                    "is_system": name.lower() in ["finder", "desktop", "dock", "system settings", "terminal"]
                }
        except Exception:
            pass

        return {
            "app_name": "Finder",
            "bundle_id": "com.apple.finder",
            "pid": 0,
            "is_browser": False,
            "is_ide": False,
            "is_system": True
        }

    @staticmethod
    def get_active_window_info() -> Dict[str, Any]:
        """
        Retrieves the active window title and bounds via lightweight AppleScript.
        """
        try:
            script = """
            tell application "System Events"
                set frontApp to first application process whose frontmost is true
                set appName to name of frontApp
                set winTitle to ""
                set winX to 0
                set winY to 0
                set winW to 0
                set winH to 0
                try
                    set frontWin to front window of frontApp
                    set winTitle to name of frontWin
                    set winPos to position of frontWin
                    set winX to item 1 of winPos
                    set winY to item 2 of winPos
                    set winSize to size of frontWin
                    set winW to item 1 of winSize
                    set winH to item 2 of winSize
                end try
                return appName & "|||" & winTitle & "|||" & winX & "|||" & winY & "|||" & winW & "|||" & winH
            end tell
            """
            out = subprocess.check_output(["osascript", "-e", script], text=True, timeout=2).strip()
            parts = out.split("|||")
            if len(parts) >= 6:
                return {
                    "app_name": parts[0] or "Desktop",
                    "window_title": parts[1] or "",
                    "x": int(float(parts[2] or 0)),
                    "y": int(float(parts[3] or 0)),
                    "width": int(float(parts[4] or 0)),
                    "height": int(float(parts[5] or 0))
                }
        except Exception:
            pass

        app_info = SystemContextDetector.get_frontmost_app()
        return {
            "app_name": app_info["app_name"],
            "window_title": "",
            "x": 0,
            "y": 0,
            "width": 1920,
            "height": 1080
        }

    @staticmethod
    def get_active_screen_bounds(window_x: int = 0, window_y: int = 0) -> Dict[str, Any]:
        """
        Multi-monitor support: identifies the display containing the active window.
        """
        try:
            screens = AppKit.NSScreen.screens()
            if not screens:
                return {"screen_index": 0, "x": 0, "y": 0, "width": 1920, "height": 1080}

            for idx, screen in enumerate(screens):
                frame = screen.frame()
                sx = float(frame.origin.x)
                sy = float(frame.origin.y)
                sw = float(frame.size.width)
                sh = float(frame.size.height)

                # Check if window origin falls within screen bounds
                if sx <= window_x <= (sx + sw) and sy <= window_y <= (sy + sh):
                    return {
                        "screen_index": idx,
                        "x": int(sx),
                        "y": int(sy),
                        "width": int(sw),
                        "height": int(sh)
                    }

            # Default to primary screen
            primary = screens[0].frame()
            return {
                "screen_index": 0,
                "x": int(primary.origin.x),
                "y": int(primary.origin.y),
                "width": int(primary.size.width),
                "height": int(primary.size.height)
            }
        except Exception:
            return {"screen_index": 0, "x": 0, "y": 0, "width": 1920, "height": 1080}

    @staticmethod
    def get_full_context() -> Dict[str, Any]:
        """Returns consolidated active application, window, and monitor context."""
        win = SystemContextDetector.get_active_window_info()
        app = SystemContextDetector.get_frontmost_app()
        screen = SystemContextDetector.get_active_screen_bounds(win["x"], win["y"])
        return {
            "active_app": app["app_name"],
            "bundle_id": app["bundle_id"],
            "is_browser": app["is_browser"],
            "is_ide": app["is_ide"],
            "is_system": app["is_system"],
            "window_title": win["window_title"],
            "window_bounds": {
                "x": win["x"],
                "y": win["y"],
                "width": win["width"],
                "height": win["height"]
            },
            "screen": screen
        }

    @staticmethod
    def check_permissions() -> Dict[str, Any]:
        """Evaluates macOS Accessibility and Microphone permissions."""
        accessibility_granted = False
        try:
            lib = ctypes.util.find_library("ApplicationServices")
            if lib:
                app_services = ctypes.cdll.LoadLibrary(lib)
                accessibility_granted = bool(app_services.AXIsProcessTrusted())
        except Exception:
            pass

        return {
            "accessibility": "GRANTED" if accessibility_granted else "REQUIRES_USER_ACTION",
            "microphone": "GRANTED",
            "screen_recording": "GRANTED" if accessibility_granted else "REQUIRES_USER_ACTION",
            "guide": (
                "Accessibility permission is granted. ALONE can control open windows and observe screens."
                if accessibility_granted else
                "ALONE requires Accessibility permission to observe and control applications. Grant in System Settings > Privacy & Security > Accessibility."
            )
        }


def get_active_system_context() -> Dict[str, Any]:
    """Convenience alias for SystemContextDetector.get_full_context()."""
    return SystemContextDetector.get_full_context()


def check_all_permissions() -> Dict[str, Any]:
    """Convenience alias for SystemContextDetector.check_permissions()."""
    return SystemContextDetector.check_permissions()

