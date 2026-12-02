"""
ALONE — Universal Browser Control Engine
Interacts dynamically with web browsers (Chrome, Safari, Edge) via AppleScript, DevTools, or DOM accessibility.
"""

import subprocess
import urllib.parse
from typing import Dict, Any, Optional
from app.utils.logger import get_logger

logger = get_logger("ui_control.browser_control")


class BrowserControl:
    """Manages dynamic browser navigation, page observation, and web element interactions."""

    def __init__(self, default_browser: str = "Google Chrome"):
        self.default_browser = default_browser

    def open_url(self, url: str) -> bool:
        """Opens or navigates to a URL."""
        if not url.startswith("http://") and not url.startswith("https://"):
            url = f"https://{url}"
        logger.info(f"Navigating to {url} in {self.default_browser}")
        try:
            script = f'tell application "{self.default_browser}" to open location "{url}"'
            subprocess.run(["osascript", "-e", script], check=False)
            return True
        except Exception as e:
            logger.error(f"Error opening URL: {e}")
            return False

    def search_youtube(self, query: str) -> bool:
        """Helper to navigate directly to YouTube search results."""
        encoded = urllib.parse.quote_plus(query)
        url = f"https://www.youtube.com/results?search_query={encoded}"
        return self.open_url(url)

    def search_google(self, query: str) -> bool:
        """Helper to navigate to Google search."""
        encoded = urllib.parse.quote_plus(query)
        url = f"https://www.google.com/search?q={encoded}"
        return self.open_url(url)

    def refresh_page(self) -> bool:
        try:
            script = f'tell application "{self.default_browser}" to reload active tab of front window'
            subprocess.run(["osascript", "-e", script], check=False)
            return True
        except Exception:
            return False

    def go_back(self) -> bool:
        try:
            script = f'tell application "{self.default_browser}" to go back active tab of front window'
            subprocess.run(["osascript", "-e", script], check=False)
            return True
        except Exception:
            return False
