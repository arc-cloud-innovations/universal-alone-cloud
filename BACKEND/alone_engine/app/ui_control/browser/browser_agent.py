"""
ALONE Dynamic UI Control Engine - Browser Agent
Coordinates high-level and primitive actions inside browser pages (Chrome, Safari).
"""

import subprocess
from typing import Optional
from app.ui_control.action_primitives import UIElement
from app.utils.logger import get_logger

logger = get_logger("ui_control.browser.agent")


class BrowserAgent:
    """Executes safe primitive actions within web browsers."""

    @classmethod
    def open_url(cls, url: str, browser: str = "Google Chrome") -> bool:
        """Navigates the browser to the specified URL."""
        clean_browser = "Google Chrome" if "chrome" in browser.lower() else "Safari"
        target_url = url if url.startswith("http") else f"https://{url}"
        
        if clean_browser == "Google Chrome":
            script = f'''
            tell application "Google Chrome"
                activate
                if (count of windows) = 0 then
                    make new window
                end if
                set URL of active tab of front window to "{target_url}"
            end tell
            '''
        else:
            script = f'''
            tell application "Safari"
                activate
                if (count of documents) = 0 then
                    make new document
                end if
                set URL of front document to "{target_url}"
            end tell
            '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            return res.returncode == 0
        except Exception as e:
            logger.warning(f"Failed to open URL '{target_url}' in {clean_browser}: {e}")
            return False

    @classmethod
    def focus_element(cls, element: UIElement, browser: str = "Google Chrome") -> bool:
        """Focuses an element in the browser DOM."""
        clean_browser = "Google Chrome" if "chrome" in browser.lower() else "Safari"
        elem_id = element.id

        js = f'''
        (function() {{
            const el = document.getElementById("{elem_id}") || 
                       document.querySelector("input, textarea") ||
                       document.querySelector("[role='search'] input");
            if (el) {{
                el.focus();
                return "OK";
            }}
            return "NOT_FOUND";
        }})()
        '''
        clean_js = js.replace('\\', '\\\\').replace('"', '\\"').replace('\n', ' ')

        if clean_browser == "Google Chrome":
            script = f'tell application "Google Chrome" to execute active tab of front window javascript "{clean_js}"'
        else:
            script = f'tell application "Safari" to do JavaScript "{clean_js}" in front document'

        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            if "OK" in res.stdout:
                return True
        except Exception as e:
            logger.warning(f"Error focusing browser element: {e}")

        # Level 3 fallback: YouTube native '/' shortcut, or Command+F, or Tab
        from app.ui_control.macos.keyboard import MacOSKeyboard
        script = f'tell application "{clean_browser}" to activate'
        subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
        if any(term in (element.name or element.role or element.id).lower() for term in ["search", "textbox", "input"]):
            MacOSKeyboard.press_key("/", app_name=clean_browser)
            return True
        return False

    @classmethod
    def type_text(cls, text: str, element: Optional[UIElement] = None, browser: str = "Google Chrome") -> bool:
        """Types text into an element via DOM value update + dispatchEvent or native keystroke."""
        clean_browser = "Google Chrome" if "chrome" in browser.lower() else "Safari"
        clean_text = text.replace('\\', '\\\\').replace('"', '\\"')

        # 1. First attempt direct DOM value assignment if element exists
        if element and element.id:
            js = f'''
            (function() {{
                const el = document.getElementById("{element.id}") || document.activeElement;
                if (el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA')) {{
                    el.value = "{clean_text}";
                    el.dispatchEvent(new Event('input', {{ bubbles: true }}));
                    el.dispatchEvent(new Event('change', {{ bubbles: true }}));
                    return "OK";
                }}
                return "FALLBACK";
            }})()
            '''
            clean_js = js.replace('\\', '\\\\').replace('"', '\\"').replace('\n', ' ')
            if clean_browser == "Google Chrome":
                cmd = f'tell application "Google Chrome" to execute active tab of front window javascript "{clean_js}"'
            else:
                cmd = f'tell application "Safari" to do JavaScript "{clean_js}" in front document'
            try:
                res = subprocess.run(["osascript", "-e", cmd], capture_output=True, text=True, timeout=3)
                if "OK" in res.stdout:
                    return True
            except Exception:
                pass

        # 2. Fallback to native system keystrokes into focused element
        script = f'''
        tell application "{clean_browser}" to activate
        tell application "System Events"
            keystroke "{clean_text}"
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            return res.returncode == 0
        except Exception as e:
            logger.warning(f"Error typing text in browser: {e}")
            return False

    @classmethod
    def click_element(cls, element: UIElement, browser: str = "Google Chrome") -> bool:
        """Clicks an element via DOM click() or URL navigation (for links)."""
        clean_browser = "Google Chrome" if "chrome" in browser.lower() else "Safari"

        # If it's a link with href, navigate directly (fastest Level 1 path)
        href = element.metadata.get("href")
        if href and href.startswith("http"):
            return cls.open_url(href, clean_browser)

        elem_id = element.id
        js = f'''
        (function() {{
            const el = document.getElementById("{elem_id}");
            if (el) {{
                el.click();
                return "OK";
            }}
            return "NOT_FOUND";
        }})()
        '''
        clean_js = js.replace('\\', '\\\\').replace('"', '\\"').replace('\n', ' ')
        if clean_browser == "Google Chrome":
            script = f'tell application "Google Chrome" to execute active tab of front window javascript "{clean_js}"'
        else:
            script = f'tell application "Safari" to do JavaScript "{clean_js}" in front document'

        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            if "OK" in res.stdout:
                return True
        except Exception:
            pass

        # Fallback to coordinate click if bounds available
        if element.bounds and element.bounds.width > 0:
            from app.ui_control.macos.mouse import MacOSMouse
            return MacOSMouse.click_bounds(element.bounds)

        # Level 3 fallback: for 'first video' or result items on YouTube
        if "first_video" in element.id or "video" in (element.name or "").lower():
            script = f'''
            tell application "{clean_browser}" to activate
            delay 0.2
            tell application "System Events"
                key code 48 -- Tab
                delay 0.1
                key code 36 -- Return
            end tell
            '''
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            return res.returncode == 0

        return False

    @classmethod
    def scroll(cls, direction: str = "down", browser: str = "Google Chrome") -> bool:
        """Scrolls the webpage down or up."""
        clean_browser = "Google Chrome" if "chrome" in browser.lower() else "Safari"
        delta = 600 if direction.lower() in ["down", "next"] else -600
        js = f'window.scrollBy({{ top: {delta}, behavior: "smooth" }}); "OK"'

        if clean_browser == "Google Chrome":
            script = f'tell application "Google Chrome" to execute active tab of front window javascript "{js}"'
        else:
            script = f'tell application "Safari" to do JavaScript "{js}" in front document'
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            return res.returncode == 0
        except Exception:
            # Fallback to key code 121 (Page Down) or 116 (Page Up)
            from app.ui_control.macos.keyboard import MacOSKeyboard
            key = "pagedown" if delta > 0 else "pageup"
            return MacOSKeyboard.press_key(key, app_name=clean_browser)

    @classmethod
    def navigate(cls, action: str = "back", browser: str = "Google Chrome") -> bool:
        """Navigates back, forward, or reloads."""
        clean_browser = "Google Chrome" if "chrome" in browser.lower() else "Safari"
        if action == "back":
            js = "window.history.back(); 'OK'"
        elif action == "forward":
            js = "window.history.forward(); 'OK'"
        else:
            js = "window.location.reload(); 'OK'"

        if clean_browser == "Google Chrome":
            script = f'tell application "Google Chrome" to execute active tab of front window javascript "{js}"'
        else:
            script = f'tell application "Safari" to do JavaScript "{js}" in front document'
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            return res.returncode == 0
        except Exception as e:
            logger.warning(f"Failed to navigate {action}: {e}")
            return False
