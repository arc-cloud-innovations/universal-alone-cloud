"""
ALONE Dynamic UI Control Engine - Screen Observer
Observes window bounds, screen geometry, and display dimensions.
"""

import subprocess
from typing import Dict, Any, Optional
from app.utils.logger import get_logger

logger = get_logger("ui_control.macos.screen_observer")


class MacOSScreenObserver:
    """Provides screen layout and window geometry metadata."""

    @classmethod
    def get_screen_bounds(cls) -> Dict[str, float]:
        script = '''
        tell application "Finder"
            set b to bounds of window of desktop
            return "" & (item 3 of b) & "x" & (item 4 of b)
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
            if res.returncode == 0 and "x" in res.stdout:
                w, h = res.stdout.strip().split("x")
                return {"width": float(w), "height": float(h)}
        except Exception:
            pass
        return {"width": 1920.0, "height": 1080.0}

    @classmethod
    def get_active_window_bounds(cls, app_name: str) -> Optional[Dict[str, float]]:
        script = f'''
        tell application "System Events"
            try
                tell process "{app_name}"
                    set win to front window
                    set pos to position of win
                    set sz to size of win
                    return "" & (item 1 of pos) & "," & (item 2 of pos) & "," & (item 1 of sz) & "," & (item 2 of sz)
                end tell
            on error
                return ""
            end try
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
            if res.returncode == 0 and "," in res.stdout:
                parts = [float(p.strip()) for p in res.stdout.strip().split(",") if p.strip()]
                if len(parts) == 4:
                    return {"x": parts[0], "y": parts[1], "width": parts[2], "height": parts[3]}
        except Exception as e:
            logger.warning(f"Failed to get active window bounds for '{app_name}': {e}")
        return None
