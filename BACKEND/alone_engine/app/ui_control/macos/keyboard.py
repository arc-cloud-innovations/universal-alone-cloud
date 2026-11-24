"""
ALONE Dynamic UI Control Engine - macOS Keyboard Controller
Handles safe keystroke injection, text typing, and shortcut execution.
"""

import subprocess
from typing import Optional, List
from app.utils.logger import get_logger

logger = get_logger("ui_control.macos.keyboard")


class MacOSKeyboard:
    """Safe keyboard interaction controller for macOS."""

    KEY_CODES = {
        "enter": 36,
        "return": 36,
        "tab": 48,
        "space": 49,
        "backspace": 51,
        "delete": 51,
        "escape": 53,
        "command": 55,
        "shift": 56,
        "capslock": 57,
        "option": 58,
        "control": 59,
        "rightshift": 60,
        "rightoption": 61,
        "rightcontrol": 62,
        "home": 115,
        "pageup": 116,
        "forwarddelete": 117,
        "end": 119,
        "pagedown": 121,
        "leftarrow": 123,
        "rightarrow": 124,
        "downarrow": 125,
        "uparrow": 126
    }

    @classmethod
    def type_text(cls, text: str, app_name: Optional[str] = None) -> bool:
        """Types text into the currently focused element."""
        clean = text.replace('\\', '\\\\').replace('"', '\\"')
        activate = f'tell application "{app_name}" to activate\n' if app_name else ''
        script = f'''
        {activate}
        tell application "System Events"
            keystroke "{clean}"
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            return res.returncode == 0
        except Exception as e:
            logger.warning(f"Error typing text: {e}")
            return False

    @classmethod
    def press_key(cls, key_name: str, modifiers: Optional[List[str]] = None, app_name: Optional[str] = None) -> bool:
        """Sends a keycode or keystroke, optionally with modifiers ('command down', 'shift down', etc.)."""
        clean_key = key_name.strip().lower()
        activate = f'tell application "{app_name}" to activate\n' if app_name else ''
        
        using_clause = ""
        if modifiers:
            mod_strs = [f"{m.lower()} down" for m in modifiers]
            using_clause = f" using {{{', '.join(mod_strs)}}}"

        if clean_key in cls.KEY_CODES:
            code = cls.KEY_CODES[clean_key]
            script = f'''
            {activate}
            tell application "System Events"
                key code {code}{using_clause}
            end tell
            '''
        else:
            # Single character keystroke
            script = f'''
            {activate}
            tell application "System Events"
                keystroke "{clean_key}"{using_clause}
            end tell
            '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            return res.returncode == 0
        except Exception as e:
            logger.warning(f"Error pressing key '{key_name}': {e}")
            return False
