import subprocess
import urllib.parse
import urllib.request
import re
from typing import Dict, Any, Optional
from app.utils.logger import get_logger

logger = get_logger("agent.macos.browser")


class MacOSBrowserController:
    """Controls web browsers (Google Chrome, Safari, etc.) on macOS."""

    CHROME_APP = "Google Chrome"
    SAFARI_APP = "Safari"

    @classmethod
    def is_chrome_installed(cls) -> bool:
        import os
        return (
            os.path.exists("/Applications/Google Chrome.app") or
            os.path.exists(os.path.expanduser("~/Applications/Google Chrome.app"))
        )

    @classmethod
    def search(cls, query: str, browser: str = "Google Chrome", engine: str = "google") -> Dict[str, Any]:
        """Opens search query in the designated or default browser."""
        clean_query = query.strip()
        if not clean_query:
            return {"success": False, "message": "Search query is empty."}

        lower_query = clean_query.lower()

        # Check if user just wants to open YouTube homepage
        if lower_query in ["youtube", "the youtube", "open youtube", "open the youtube"]:
            return cls.open_url(url="https://www.youtube.com", browser=browser, query_label="YouTube")

        # Clean search query if prefixed with "search for" or "for"
        search_terms = clean_query
        for prefix in ["search for ", "search ", "find ", "look up "]:
            if lower_query.startswith(prefix):
                search_terms = clean_query[len(prefix):].strip()
                break

        encoded = urllib.parse.quote(search_terms)
        if engine.lower() == "youtube" or "youtube" in lower_query:
            # Strip word "youtube" from search terms if it was just directing the engine
            clean_yt = re.sub(r"\b(on|in|from)?\s*youtube\b", "", search_terms, flags=re.IGNORECASE).strip()
            if not clean_yt:
                return cls.open_url(url="https://www.youtube.com", browser=browser, query_label="YouTube")
            url = f"https://www.youtube.com/results?search_query={urllib.parse.quote(clean_yt)}"
            return cls.open_url(url=url, browser=browser, query_label=clean_yt)
        elif engine.lower() == "wikipedia":
            url = f"https://en.wikipedia.org/wiki/Special:Search?search={encoded}"
        elif engine.lower() == "duckduckgo":
            url = f"https://duckduckgo.com/?q={encoded}"
        else:
            url = f"https://www.google.com/search?q={encoded}"

        return cls.open_url(url=url, browser=browser, query_label=search_terms)

    @classmethod
    def open_url(cls, url: str, browser: str = "Google Chrome", query_label: Optional[str] = None) -> Dict[str, Any]:
        """Navigates to a URL in Google Chrome (or falls back to default browser / Safari)."""
        target_url = url.strip()
        if not target_url.startswith("http://") and not target_url.startswith("https://"):
            target_url = f"https://{target_url}"

        target_browser = browser.strip() if browser else cls.CHROME_APP

        # Preferred path: Google Chrome via AppleScript / open
        if cls.CHROME_APP.lower() in target_browser.lower() and cls.is_chrome_installed():
            try:
                # First try navigating active tab if Chrome is already open
                nav_script = f'''
                tell application "Google Chrome"
                    if (count of windows) > 0 then
                        set URL of active tab of front window to "{target_url}"
                        activate
                        return "NAVIGATED"
                    end if
                end tell
                '''
                res_nav = subprocess.run(["osascript", "-e", nav_script], capture_output=True, text=True, timeout=4)
                if "NAVIGATED" in res_nav.stdout:
                    label = f" for '{query_label}'" if query_label else ""
                    return {
                        "success": True,
                        "browser": "Google Chrome",
                        "url": target_url,
                        "message": f"Google Chrome navigated to: {target_url}{label}"
                    }

                # Otherwise launch Chrome
                res = subprocess.run(
                    ["open", "-a", "Google Chrome", target_url],
                    capture_output=True,
                    text=True,
                    timeout=6
                )
                if res.returncode == 0:
                    subprocess.run(["osascript", "-e", 'tell application "Google Chrome" to activate'], capture_output=True, timeout=3)
                    label = f" for '{query_label}'" if query_label else ""
                    return {
                        "success": True,
                        "browser": "Google Chrome",
                        "url": target_url,
                        "message": f"Google Chrome opened successfully{label}. Navigated to: {target_url}"
                    }
            except Exception as e:
                logger.warning(f"Error launching Chrome: {e}. Trying fallback...")

        # Secondary path: Default browser open
        try:
            res = subprocess.run(["open", target_url], capture_output=True, text=True, timeout=6)
            if res.returncode == 0:
                label = f" for '{query_label}'" if query_label else ""
                return {
                    "success": True,
                    "browser": "Default Browser",
                    "url": target_url,
                    "message": f"Browser opened successfully{label}. Navigated to: {target_url}"
                }
            return {
                "success": False,
                "browser": target_browser,
                "url": target_url,
                "message": f"Could not launch browser: {res.stderr.strip() or 'Unknown error'}"
            }
        except Exception as e:
            return {
                "success": False,
                "browser": target_browser,
                "url": target_url,
                "message": f"Failed to open browser URL: {str(e)}"
            }

    @classmethod
    def control(cls, action: str, browser: str = "Google Chrome") -> Dict[str, Any]:
        """Controls browser tabs and navigation via AppleScript."""
        clean_action = action.strip().lower()
        target_app = "Google Chrome" if "chrome" in browser.lower() else "Safari"

        scripts = {
            "new_tab": f'tell application "{target_app}" to tell front window to make new tab',
            "close_tab": f'tell application "{target_app}" to tell front window to close active tab',
            "reload": f'tell application "{target_app}" to tell front window to reload active tab',
            "focus": f'tell application "{target_app}" to activate',
            "back": f'''
                tell application "{target_app}" to activate
                tell application "System Events" to tell process "{target_app}" to key code 123 using command down
            ''',
            "forward": f'''
                tell application "{target_app}" to activate
                tell application "System Events" to tell process "{target_app}" to key code 124 using command down
            ''',
        }

        script = scripts.get(clean_action)
        if not script:
            return {"success": False, "message": f"Browser control action '{clean_action}' not supported."}

        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            if res.returncode == 0:
                return {"success": True, "action": clean_action, "message": f"{target_app} executed {clean_action}."}
            return {"success": False, "message": f"Could not execute {clean_action}: {res.stderr.strip()}"}
        except Exception as e:
            return {"success": False, "message": f"Error controlling {target_app}: {str(e)}"}

    @classmethod
    def scroll(cls, direction: str = "down", amount: str = "normal", browser: str = "Google Chrome") -> Dict[str, Any]:
        """Smoothly scrolls the active browser window up, down, to top, or to bottom."""
        clean_dir = direction.strip().lower()
        target_app = "Google Chrome" if "chrome" in browser.lower() else "Safari"

        # Key codes:
        # 121 = Page Down, 116 = Page Up, 115 = Home (top), 119 = End (bottom)
        # 125 = Down Arrow, 126 = Up Arrow
        if clean_dir in ["top", "to_top", "beginning"]:
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to key code 115
            '''
            msg = "Scrolled to the top of the page."
        elif clean_dir in ["bottom", "to_bottom", "end"]:
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to key code 119
            '''
            msg = "Scrolled to the bottom of the page."
        elif clean_dir in ["up", "scroll_up", "page_up", "move_up"]:
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to key code 116
            '''
            msg = "Scrolled up."
        else:
            # Default: scroll down / page down
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to key code 121
            '''
            msg = "Scrolled down."

        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            if res.returncode == 0:
                return {"success": True, "direction": clean_dir, "message": msg}
            return {"success": False, "message": f"Scroll failed: {res.stderr.strip()}"}
        except Exception as e:
            return {"success": False, "message": f"Scroll error: {str(e)}"}

    @classmethod
    def click_element(cls, target: str = "first_video", index: int = 1, browser: str = "Google Chrome") -> Dict[str, Any]:
        """Clicks elements on screen (e.g. first YouTube video or search result)."""
        target_app = "Google Chrome" if "chrome" in browser.lower() else "Safari"

        # Check if front window is currently on a YouTube search result page
        try:
            url_script = f'''
            tell application "{target_app}"
                if (count of windows) > 0 then
                    return URL of active tab of front window
                end if
            end tell
            '''
            url_res = subprocess.run(["osascript", "-e", url_script], capture_output=True, text=True, timeout=3)
            current_url = url_res.stdout.strip()
        except Exception:
            current_url = ""

        # If on YouTube search results, resolve the top video URL and navigate directly
        if "youtube.com/results" in current_url:
            match = re.search(r"search_query=([^&]+)", current_url)
            if match:
                query_str = urllib.parse.unquote(match.group(1))
                try:
                    import ssl
                    ctx = ssl._create_unverified_context()
                    req = urllib.request.Request(current_url, headers={"User-Agent": "Mozilla/5.0"})
                    html = urllib.request.urlopen(req, context=ctx, timeout=4).read().decode("utf-8")
                    vids = list(dict.fromkeys(re.findall(r"/watch\?v=([a-zA-Z0-9_-]{11})", html)))
                    idx = max(0, min(index - 1, len(vids) - 1))
                    if vids:
                        vid_url = f"https://www.youtube.com/watch?v={vids[idx]}"
                        cls.open_url(url=vid_url, browser=target_app, query_label=f"Video #{index}")
                        return {
                            "success": True,
                            "target": target,
                            "index": index,
                            "message": f"Opened video #{index} on YouTube ({vid_url})."
                        }
                except Exception as e:
                    logger.warning(f"Failed direct video ID resolution: {e}")

        # GUI keyboard fallback: Focus window and press Tab -> Return to select top result
        gui_script = f'''
        tell application "{target_app}" to activate
        tell application "System Events"
            delay 0.1
            key code 48 -- Tab
            delay 0.1
            key code 48 -- Tab
            delay 0.1
            key code 36 -- Return
        end tell
        '''
        try:
            res = subprocess.run(["osascript", "-e", gui_script], capture_output=True, text=True, timeout=5)
            if res.returncode == 0:
                return {"success": True, "target": target, "message": f"Clicked item #{index} on {target_app}."}
            return {"success": False, "message": f"Click element failed: {res.stderr.strip()}"}
        except Exception as e:
            return {"success": False, "message": f"Click element error: {str(e)}"}

    @classmethod
    def media_action(cls, action: str = "toggle", browser: str = "Google Chrome") -> Dict[str, Any]:
        """Controls video and media playback on screen (play, pause, mute, fullscreen)."""
        clean_action = action.strip().lower()
        target_app = "Google Chrome" if "chrome" in browser.lower() else "Safari"

        # YouTube universal shortcuts:
        # 'k' or space = play/pause
        # 'm' = mute/unmute
        # 'f' = fullscreen
        # 'Shift+N' = next video
        if clean_action in ["pause", "stop", "freeze"]:
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to keystroke "k"
            '''
            msg = "Paused video playback."
        elif clean_action in ["play", "resume", "start"]:
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to keystroke "k"
            '''
            msg = "Resumed video playback."
        elif clean_action in ["mute", "unmute", "audio"]:
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to keystroke "m"
            '''
            msg = "Toggled audio mute."
        elif clean_action in ["fullscreen", "maximize_video"]:
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to keystroke "f"
            '''
            msg = "Toggled fullscreen video."
        elif clean_action in ["next", "skip"]:
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to keystroke "N" using shift down
            '''
            msg = "Skipped to next video."
        else:
            # Universal toggle
            script = f'''
            tell application "{target_app}" to activate
            tell application "System Events" to keystroke "k"
            '''
            msg = "Toggled media playback."

        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            if res.returncode == 0:
                return {"success": True, "action": clean_action, "message": msg}
            return {"success": False, "message": f"Media control failed: {res.stderr.strip()}"}
        except Exception as e:
            return {"success": False, "message": f"Media control error: {str(e)}"}

