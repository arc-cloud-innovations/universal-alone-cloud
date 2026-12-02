from typing import Dict, Any, List
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability


class BrowserSearchTool(Tool):
    """Searches the web in Google Chrome or default browser."""

    @property
    def name(self) -> str:
        return "browser_search"

    @property
    def description(self) -> str:
        return "Opens Google Chrome (or system browser) and searches for queries, videos, articles, movies, or research."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "query": {"type": "string", "description": "The search query (e.g. 'new telugu movies', 'latest AI news')."},
                "browser": {"type": "string", "description": "Browser to launch, defaults to 'Google Chrome'."},
                "engine": {"type": "string", "description": "Search engine: 'google', 'youtube', 'wikipedia'."}
            },
            "required": ["query"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        query = kwargs.get("query", "")
        browser = kwargs.get("browser", "Google Chrome")
        engine = kwargs.get("engine", "google")
        return agent.execute_tool("browser_search", {
            "query": query,
            "browser": browser,
            "engine": engine
        })


class OpenUrlTool(Tool):
    """Opens a website or URL in Google Chrome or default browser."""

    @property
    def name(self) -> str:
        return "open_url"

    @property
    def description(self) -> str:
        return "Navigates to a specific website or URL in Google Chrome or default browser."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "url": {"type": "string", "description": "Target website URL (e.g. 'https://youtube.com', 'github.com')."},
                "browser": {"type": "string", "description": "Browser to launch, defaults to 'Google Chrome'."}
            },
            "required": ["url"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        url = kwargs.get("url", "")
        browser = kwargs.get("browser", "Google Chrome")
        return agent.execute_tool("open_url", {"url": url, "browser": browser})


class BrowserControlTool(Tool):
    """Controls Google Chrome or browser tabs."""

    @property
    def name(self) -> str:
        return "browser_control"

    @property
    def description(self) -> str:
        return "Controls browser tabs: 'new_tab', 'close_tab', 'reload', or 'focus'."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {"type": "string", "description": "Action: 'new_tab', 'close_tab', 'reload', 'focus'."},
                "browser": {"type": "string", "description": "Target browser, defaults to 'Google Chrome'."}
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "new_tab")
        browser = kwargs.get("browser", "Google Chrome")
        return agent.execute_tool("browser_control", {"action": action, "browser": browser})


class ScreenScrollTool(Tool):
    """Scrolls the active window or Chrome page up, down, top, or bottom."""

    @property
    def name(self) -> str:
        return "screen_scroll"

    @property
    def description(self) -> str:
        return "Scrolls the open window (Google Chrome, browser, or active app) up, down, to the top, or to the bottom."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "direction": {"type": "string", "description": "Direction to scroll: 'down', 'up', 'top', 'bottom'."},
                "amount": {"type": "string", "description": "Scroll magnitude: 'normal', 'page', 'small'."},
                "browser": {"type": "string", "description": "Target browser, defaults to 'Google Chrome'."}
            },
            "required": ["direction"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.SCREEN_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        direction = kwargs.get("direction", "down")
        amount = kwargs.get("amount", "normal")
        browser = kwargs.get("browser", "Google Chrome")
        return agent.execute_tool("screen_scroll", {
            "direction": direction,
            "amount": amount,
            "browser": browser
        })


class ScreenClickTool(Tool):
    """Clicks on screen elements, search results, or video thumbnails."""

    @property
    def name(self) -> str:
        return "screen_click"

    @property
    def description(self) -> str:
        return "Clicks the specified result, video, or link on screen (e.g. 'first_video', 'first_result', or index 1, 2, 3)."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "target": {"type": "string", "description": "Target element or concept: 'first_video', 'first_result', or title."},
                "index": {"type": "integer", "description": "1-based result index (1 for first, 2 for second)."},
                "browser": {"type": "string", "description": "Target browser, defaults to 'Google Chrome'."}
            }
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.SCREEN_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        target = kwargs.get("target", "first_video")
        index = int(kwargs.get("index", 1))
        browser = kwargs.get("browser", "Google Chrome")
        return agent.execute_tool("screen_click", {
            "target": target,
            "index": index,
            "browser": browser
        })


class MediaControlTool(Tool):
    """Controls video and media playback on screen."""

    @property
    def name(self) -> str:
        return "media_control"

    @property
    def description(self) -> str:
        return "Controls media playback on screen: 'play', 'pause', 'toggle', 'mute', 'unmute', 'fullscreen', 'next'."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {"type": "string", "description": "Playback action: 'play', 'pause', 'toggle', 'mute', 'unmute', 'fullscreen', 'next'."},
                "browser": {"type": "string", "description": "Target browser, defaults to 'Google Chrome'."}
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "toggle")
        browser = kwargs.get("browser", "Google Chrome")
        return agent.execute_tool("media_control", {
            "action": action,
            "browser": browser
        })


class WindowControlTool(Tool):
    """Controls window focus, minimization, and maximization."""

    @property
    def name(self) -> str:
        return "window_control"

    @property
    def description(self) -> str:
        return "Controls window states: 'focus', 'minimize', 'maximize', 'fullscreen'."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {"type": "string", "description": "Window action: 'focus', 'minimize', 'maximize', 'fullscreen'."},
                "app_name": {"type": "string", "description": "Application name (e.g. 'Google Chrome', 'Safari')."}
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "focus")
        app_name = kwargs.get("app_name", "")
        return agent.execute_tool("window_control", {
            "action": action,
            "app_name": app_name
        })

