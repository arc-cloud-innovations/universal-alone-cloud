import subprocess
import os
from typing import Dict, Any, List
from app.system.application_manager import ApplicationManager
from app.utils.logger import get_logger

logger = get_logger("agent.macos.applications")

APP_ALIASES = {
    "chrome": "Google Chrome",
    "google chrome": "Google Chrome",
    "vs code": "Visual Studio Code",
    "vscode": "Visual Studio Code",
    "code": "Visual Studio Code",
    "finder": "Finder",
    "safari": "Safari",
    "terminal": "Terminal",
    "notes": "Notes",
    "apple notes": "Notes",
    "note": "Notes",
}


class MacOSApplicationController:
    """Manages application launching, focusing, and termination on macOS."""

    @classmethod
    def resolve_app_name(cls, query: str) -> str:
        clean = query.strip()
        lower = clean.lower()
        if lower in APP_ALIASES:
            return APP_ALIASES[lower]

        # Scan installed apps for partial match
        installed = ApplicationManager.get_installed_applications()
        for app in installed:
            if lower == app.lower() or lower in app.lower():
                return app
        return clean

    @classmethod
    def open_application(cls, app_name: str) -> Dict[str, Any]:
        """Launches an application using the macOS 'open -a' command."""
        target_name = cls.resolve_app_name(app_name)
        logger.info(f"Opening application '{target_name}' (requested: '{app_name}') on macOS")
        try:
            res = subprocess.run(
                ["open", "-a", target_name],
                capture_output=True,
                text=True,
                timeout=5
            )
            if res.returncode == 0:
                return {
                    "success": True,
                    "message": f"{target_name} was launched successfully.",
                    "app_name": target_name
                }
            else:
                # Fallback: Check if target is a marked card/frame on the active window screen (e.g. Truf Cards in App Store)
                try:
                    from app.ui_control.marked_frames import MarkedFrameEngine
                    frame_res = MarkedFrameEngine.click_or_open_frame(target_query=app_name, user_command="open " + app_name)
                    if frame_res.get("success"):
                        return frame_res
                except Exception as fe:
                    logger.debug(f"Marked frame fallback notice: {fe}")

                return {
                    "success": False,
                    "message": f"Could not open {target_name}: {res.stderr.strip() or 'Application not found'}",
                    "app_name": target_name
                }
        except Exception as e:
            return {
                "success": False,
                "message": f"Failed to execute launch for {target_name}: {str(e)}",
                "app_name": target_name
            }

    @classmethod
    def close_application(cls, app_name: str) -> Dict[str, Any]:
        """Gracefully quits an application via AppleScript, or terminates if needed."""
        target_name = cls.resolve_app_name(app_name)
        logger.info(f"Closing application '{target_name}' on macOS")
        try:
            # Try graceful quit via AppleScript
            script = f'tell application "{target_name}" to quit'
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            if res.returncode == 0:
                return {
                    "success": True,
                    "message": f"{target_name} was closed.",
                    "app_name": target_name
                }
            
            # Fallback to pkill
            res_kill = subprocess.run(["pkill", "-x", target_name], capture_output=True, text=True, timeout=3)
            if res_kill.returncode == 0:
                return {
                    "success": True,
                    "message": f"{target_name} was terminated.",
                    "app_name": target_name
                }
            return {
                "success": False,
                "message": f"Could not close {target_name}: application might not be running.",
                "app_name": target_name
            }
        except Exception as e:
            return {
                "success": False,
                "message": f"Error closing {target_name}: {str(e)}",
                "app_name": target_name
            }

    @classmethod
    def control_window(cls, action: str = "focus", app_name: str = "") -> Dict[str, Any]:
        """Manages window states on macOS (minimize, maximize, focus, fullscreen)."""
        clean_action = action.strip().lower()
        target_name = cls.resolve_app_name(app_name) if app_name else ""

        if clean_action in ["focus", "switch", "activate"]:
            target = target_name or "Google Chrome"
            script = f'tell application "{target}" to activate'
            msg = f"Focused {target}."
        elif clean_action in ["minimize", "hide"]:
            if target_name:
                script = f'''
                tell application "{target_name}" to activate
                tell application "System Events" to keystroke "m" using command down
                '''
            else:
                script = 'tell application "System Events" to keystroke "m" using command down'
            msg = f"Minimized {target_name or 'active'} window."
        elif clean_action in ["maximize", "zoom"]:
            if target_name:
                script = f'''
                tell application "{target_name}" to activate
                tell application "System Events" to key code 3 using {{control down, command down}}
                '''
            else:
                script = 'tell application "System Events" to key code 3 using {control down, command down}'
            msg = f"Maximized {target_name or 'active'} window."
        elif clean_action in ["fullscreen"]:
            script = '''
            tell application "System Events"
                key code 3 using {control down, command down}
            end tell
            '''
            msg = "Toggled fullscreen window."
        else:
            target = target_name or "Google Chrome"
            script = f'tell application "{target}" to activate'
            msg = f"Switched to {target}."

        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            if res.returncode == 0:
                return {"success": True, "action": clean_action, "message": msg}
            return {"success": False, "message": f"Window control failed: {res.stderr.strip()}"}
        except Exception as e:
            return {"success": False, "message": f"Window control error: {str(e)}"}

    @classmethod
    def get_frontmost_app(cls) -> str:
        """Returns the process name of the currently active frontmost application window on macOS."""
        script = 'tell application "System Events" to get name of first application process whose frontmost is true'
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
            return res.stdout.strip() or "Finder"
        except Exception:
            return "Finder"

    @classmethod
    def search_in_active_window(cls, query: str, app_name: str = "") -> Dict[str, Any]:
        """Performs search in the active application window (App Store, Chrome, Finder, etc.)."""
        target_app = cls.resolve_app_name(app_name) if app_name else cls.get_frontmost_app()
        clean_query = query.strip()
        if not clean_query:
            return {"success": False, "message": "Search query cannot be empty."}

        logger.info(f"Executing in-window search for '{clean_query}' in '{target_app}'")

        # Activate target app first
        try:
            subprocess.run(["open", "-a", target_app], timeout=5)
            import time
            time.sleep(0.4)
        except Exception:
            pass

        # App Store specific search
        if "app store" in target_app.lower():
            clean_safe = clean_query.replace('"', '\\"')
            script = f'''
            tell application "System Events"
                tell process "App Store"
                    set frontmost to true
                    keystroke "f" using command down
                    delay 0.25
                    keystroke "{clean_safe}"
                    delay 0.2
                    key code 36
                end tell
            end tell
            '''
            msg = f"Searched for '{clean_query}' in App Store."
        elif "chrome" in target_app.lower() or "safari" in target_app.lower():
            from app.agents.macos.browser import MacOSBrowserController
            return MacOSBrowserController.search(query=clean_query, browser=target_app)
        elif "finder" in target_app.lower():
            clean_safe = clean_query.replace('"', '\\"')
            script = f'''
            tell application "System Events"
                tell process "Finder"
                    set frontmost to true
                    keystroke "f" using command down
                    delay 0.2
                    keystroke "{clean_safe}"
                    delay 0.1
                    key code 36
                end tell
            end tell
            '''
            msg = f"Searched for '{clean_query}' in Finder."
        else:
            # Universal Command + F on the active window
            clean_safe = clean_query.replace('"', '\\"')
            script = f'''
            tell application "System Events"
                tell process "{target_app}"
                    set frontmost to true
                    keystroke "f" using command down
                    delay 0.2
                    keystroke "{clean_safe}"
                    delay 0.1
                    key code 36
                end tell
            end tell
            '''
            msg = f"Searched for '{clean_query}' in {target_app}."

        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=12)
            if res.returncode == 0:
                try:
                    import threading, time
                    def _deferred_mark():
                        time.sleep(0.9)
                        from app.ui_control.marked_frames import MarkedFrameEngine
                        MarkedFrameEngine.capture_and_mark_screen(target_app)
                    threading.Thread(target=_deferred_mark, daemon=True).start()
                except Exception:
                    pass
                return {"success": True, "app": target_app, "query": clean_query, "message": msg}
            return {"success": False, "message": f"Search in {target_app} failed: {res.stderr.strip()}"}
        except Exception as e:
            return {"success": False, "message": f"Error during search in {target_app}: {str(e)}"}

    @classmethod
    def execute_screen_action(cls, action: str, text: str = "", app_name: str = "") -> Dict[str, Any]:
        """Executes general on-screen UI actions on the frontmost or specified window."""
        target_app = cls.resolve_app_name(app_name) if app_name else cls.get_frontmost_app()
        clean_action = action.strip().lower()

        logger.info(f"Executing screen action '{clean_action}' on '{target_app}' (text: '{text}')")

        if clean_action in ["click_frame", "open_frame", "use_item", "get_item"]:
            from app.ui_control.marked_frames import MarkedFrameEngine
            return MarkedFrameEngine.click_or_open_frame(target_query=text, user_command=clean_action + " " + text, app_name=target_app)

        # Build action keystroke logic
        keystroke_cmd = ""
        if clean_action in ["scroll_down", "move_down", "down"]:
            keystroke_cmd = 'key code 121'
            msg = f"Scrolled down on {target_app}."
        elif clean_action in ["scroll_up", "move_up", "up"]:
            keystroke_cmd = 'key code 116'
            msg = f"Scrolled up on {target_app}."
        elif clean_action in ["submit", "enter", "return", "press_enter"]:
            keystroke_cmd = 'key code 36'
            msg = f"Sent Enter to {target_app}."
        elif clean_action in ["escape", "cancel", "dismiss"]:
            keystroke_cmd = 'key code 53'
            msg = f"Sent Escape to {target_app}."
        elif clean_action in ["select_all"]:
            keystroke_cmd = 'keystroke "a" using command down'
            msg = f"Selected all on {target_app}."
        elif clean_action in ["copy"]:
            keystroke_cmd = 'keystroke "c" using command down'
            msg = f"Copied content from {target_app}."
        elif clean_action in ["paste"]:
            keystroke_cmd = 'keystroke "v" using command down'
            msg = f"Pasted content into {target_app}."
        elif clean_action in ["close_window", "close"]:
            keystroke_cmd = 'keystroke "w" using command down'
            msg = f"Closed window in {target_app}."
        elif clean_action in ["type", "input"]:
            clean_text = text.replace('"', '\\"')
            keystroke_cmd = f'keystroke "{clean_text}"'
            msg = f"Typed '{text}' into {target_app}."
        else:
            keystroke_cmd = ''
            msg = f"Focused {target_app}."

        activate_block = ""
        if app_name or target_app.lower() not in ["electron", "system events"]:
            activate_block = f'''
            try
                tell application "{target_app}" to activate
            end try
            '''

        script = f'''
        {activate_block}
        tell application "System Events"
            {keystroke_cmd}
        end tell
        '''

        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            if res.returncode == 0:
                return {"success": True, "app": target_app, "action": clean_action, "message": msg}
            return {"success": False, "message": f"Action on {target_app} failed: {res.stderr.strip()}"}
        except Exception as e:
            return {"success": False, "message": f"Error executing action on {target_app}: {str(e)}"}


