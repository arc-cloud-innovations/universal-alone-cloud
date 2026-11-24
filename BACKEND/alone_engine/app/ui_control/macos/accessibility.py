"""
ALONE Dynamic UI Control Engine - macOS Accessibility Inspector & Controller
Communicates with macOS System Events to query and manipulate UI elements.
"""

import json
import subprocess
from typing import Dict, Any, List, Optional
from app.utils.logger import get_logger
from app.ui_control.action_primitives import UIElement
from app.ui_control.macos.elements import MacOSElementMapper

logger = get_logger("ui_control.macos.accessibility")


class MacOSAccessibility:
    """Safely queries macOS Accessibility tree via System Events."""

    @classmethod
    def get_frontmost_app(cls) -> str:
        script = '''
        tell application "System Events"
            set frontApp to first application process whose frontmost is true
            return name of frontApp
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
            if res.returncode == 0:
                app = res.stdout.strip()
                if app and app != "System Events":
                    return app
        except Exception as e:
            logger.warning(f"Failed to get frontmost app: {e}")
        return "Finder"

    @classmethod
    def get_window_title(cls, app_name: str) -> str:
        script = f'''
        tell application "System Events"
            try
                tell process "{app_name}"
                    return name of front window
                end tell
            on error
                return ""
            end try
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
            if res.returncode == 0:
                return res.stdout.strip()
        except Exception:
            pass
        return ""

    @classmethod
    def inspect_ui_tree(cls, app_name: str, max_depth: int = 3) -> List[UIElement]:
        """Queries UI elements in the front window of the target application."""
        # AppleScript extracting buttons, text fields, popups, and static text
        script = f'''
        set output to ""
        tell application "System Events"
            try
                tell process "{app_name}"
                    set win to front window
                    
                    -- Query text fields
                    repeat with tf in (text fields of win)
                        try
                            set rName to name of tf
                            set rVal to value of tf
                            set rDesc to description of tf
                            set output to output & "ROLE:AXTextField||NAME:" & rName & "||DESC:" & rDesc & "||VAL:" & rVal & "\\n"
                        end try
                    end repeat

                    -- Query buttons
                    repeat with b in (buttons of win)
                        try
                            set bName to name of b
                            set bDesc to description of b
                            set output to output & "ROLE:AXButton||NAME:" & bName & "||DESC:" & bDesc & "\\n"
                        end try
                    end repeat

                    -- Query scroll areas and groups for nested buttons / text fields
                    repeat with sa in (scroll areas of win)
                        repeat with tf in (text fields of sa)
                            try
                                set rName to name of tf
                                set rVal to value of tf
                                set output to output & "ROLE:AXTextField||NAME:" & rName & "||VAL:" & rVal & "\\n"
                            end try
                        end repeat
                        repeat with b in (buttons of sa)
                            try
                                set bName to name of b
                                set output to output & "ROLE:AXButton||NAME:" & bName & "\\n"
                            end try
                        end repeat
                    end repeat

                end tell
            on error err
                set output to output & "ERROR:" & err
            end try
        end tell
        return output
        '''
        elements: List[UIElement] = []
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            if res.returncode == 0:
                raw_lines = res.stdout.strip().split("\n")
                for line in raw_lines:
                    line = line.strip()
                    if not line or line.startswith("ERROR:"):
                        continue
                    parts = line.split("||")
                    elem_dict: Dict[str, Any] = {}
                    for p in parts:
                        if ":" in p:
                            k, v = p.split(":", 1)
                            if k == "ROLE": elem_dict["role"] = v
                            elif k == "NAME": elem_dict["name"] = v
                            elif k == "DESC": elem_dict["description"] = v
                            elif k == "VAL": elem_dict["value"] = v
                    if elem_dict:
                        elements.append(MacOSElementMapper.from_ax_dict(elem_dict))
        except Exception as e:
            logger.warning(f"Error inspecting UI tree for '{app_name}': {e}")
        return elements

    @classmethod
    def click_element_by_semantic(cls, app_name: str, name: str, role: str = "button") -> bool:
        """Triggers accessibility click action on named element."""
        ax_role = "button" if role in ["button", "link"] else "UI element"
        script = f'''
        tell application "System Events"
            try
                tell process "{app_name}"
                    set targetElem to first {ax_role} of front window whose name contains "{name}" or description contains "{name}"
                    click targetElem
                    return "OK"
                end tell
            on error err
                return "FAIL: " & err
            end try
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            return "OK" in res.stdout
        except Exception as e:
            logger.warning(f"Error clicking element by semantic: {e}")
            return False

    @classmethod
    def focus_text_field(cls, app_name: str, name: Optional[str] = None) -> bool:
        """Focuses a text field in the active application."""
        condition = f'whose name contains "{name}" or description contains "{name}"' if name else ""
        script = f'''
        tell application "System Events"
            try
                tell process "{app_name}"
                    if "{name}" is not "" then
                        set tf to first text field of front window {condition}
                    else
                        set tf to first text field of front window
                    end if
                    set focused of tf to true
                    return "OK"
                end tell
            on error err
                return "FAIL: " & err
            end try
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            return "OK" in res.stdout
        except Exception as e:
            logger.warning(f"Error focusing text field: {e}")
            return False
