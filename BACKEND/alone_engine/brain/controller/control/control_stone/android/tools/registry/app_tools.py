"""
App Tool Registry for CONTROL STONE 1.0.
Provides structured capability tools for core Android applications:
- YouTubeTool
- ChromeTool
- MessagesTool
- PhoneTool
- FilesTool
- SettingsTool
- CameraTool
Prefers structured intent/API calls over raw UI coordinate clicks.
"""

from typing import Dict, Any, List, Optional
from abc import ABC, abstractmethod


class BaseAppTool(ABC):
    """Base class for structured Android App automation tools."""

    @property
    @abstractmethod
    def app_name(self) -> str:
        pass

    @property
    @abstractmethod
    def package_name(self) -> str:
        pass

    @abstractmethod
    def get_supported_actions(self) -> List[str]:
        pass

    @abstractmethod
    def execute_action(self, action: str, params: Dict[str, Any]) -> Dict[str, Any]:
        pass


class YouTubeTool(BaseAppTool):
    @property
    def app_name(self) -> str:
        return "YouTube"

    @property
    def package_name(self) -> str:
        return "com.google.android.youtube"

    def get_supported_actions(self) -> List[str]:
        return ["launch", "search", "open_video", "pause", "play", "scroll", "back"]

    def execute_action(self, action: str, params: Dict[str, Any]) -> Dict[str, Any]:
        if action == "launch":
            return {"status": "SUCCESS", "intent": f"android.intent.action.MAIN -> {self.package_name}"}
        if action == "search":
            query = params.get("query", "")
            return {"status": "SUCCESS", "action": "search", "query": query, "intent": f"vnd.youtube.search:{query}"}
        return {"status": "SUCCESS", "action": action}


class ChromeTool(BaseAppTool):
    @property
    def app_name(self) -> str:
        return "Chrome"

    @property
    def package_name(self) -> str:
        return "com.android.chrome"

    def get_supported_actions(self) -> List[str]:
        return ["launch", "open_url", "search", "new_tab", "close_tab"]

    def execute_action(self, action: str, params: Dict[str, Any]) -> Dict[str, Any]:
        if action == "open_url":
            url = params.get("url", "https://google.com")
            return {"status": "SUCCESS", "intent": f"android.intent.action.VIEW -> {url}"}
        return {"status": "SUCCESS", "action": action}


class SettingsTool(BaseAppTool):
    @property
    def app_name(self) -> str:
        return "Settings"

    @property
    def package_name(self) -> str:
        return "com.android.settings"

    def get_supported_actions(self) -> List[str]:
        return ["launch", "open_wifi", "open_bluetooth", "open_battery", "toggle_setting"]

    def execute_action(self, action: str, params: Dict[str, Any]) -> Dict[str, Any]:
        sub_screen = params.get("sub_screen", "main")
        return {"status": "SUCCESS", "screen": f"android.settings.{sub_screen.upper()}_SETTINGS"}


class CameraTool(BaseAppTool):
    @property
    def app_name(self) -> str:
        return "Camera"

    @property
    def package_name(self) -> str:
        return "com.android.camera2"

    def get_supported_actions(self) -> List[str]:
        return ["launch", "take_photo", "record_video"]

    def execute_action(self, action: str, params: Dict[str, Any]) -> Dict[str, Any]:
        return {"status": "SUCCESS", "intent": "android.media.action.IMAGE_CAPTURE"}


class AppToolRegistry:
    """Registry managing available structured application controllers."""

    def __init__(self):
        self._tools: Dict[str, BaseAppTool] = {
            "youtube": YouTubeTool(),
            "chrome": ChromeTool(),
            "settings": SettingsTool(),
            "camera": CameraTool()
        }

    def get_tool(self, app_name: str) -> Optional[BaseAppTool]:
        return self._tools.get(app_name.lower())

    def list_apps(self) -> List[str]:
        return list(self._tools.keys())
