from typing import Dict, Any, List
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability


class OpenAppTool(Tool):
    @property
    def name(self) -> str:
        return "open_app"

    @property
    def description(self) -> str:
        return "Opens or focuses an application on the user device by name (e.g. 'Chrome', 'Visual Studio Code')."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "app_name": {"type": "string", "description": "The name of the application to launch."}
            },
            "required": ["app_name"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        app_name = kwargs.get("app_name", "")
        if not app_name:
            return {"success": False, "message": "No application name provided."}
        return agent.execute_tool("open_app", {"app_name": app_name})


class CloseAppTool(Tool):
    @property
    def name(self) -> str:
        return "close_app"

    @property
    def description(self) -> str:
        return "Closes or terminates a running application by name."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "app_name": {"type": "string", "description": "The name of the application to close."}
            },
            "required": ["app_name"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        app_name = kwargs.get("app_name", "")
        if not app_name:
            return {"success": False, "message": "No application name provided."}
        return agent.execute_tool("close_app", {"app_name": app_name})


class GetRunningAppsTool(Tool):
    @property
    def name(self) -> str:
        return "get_running_apps"

    @property
    def description(self) -> str:
        return "Lists currently running desktop applications."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {"type": "object", "properties": {}, "required": []}

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        ctx = agent.get_system_context()
        apps = ctx.applications.running
        if not apps:
            return {"success": True, "count": 0, "apps": [], "message": "No foreground applications currently detected."}
        
        preview = ", ".join(apps[:10])
        more = f" and {len(apps) - 10} more" if len(apps) > 10 else ""
        return {
            "success": True,
            "count": len(apps),
            "apps": apps,
            "message": f"Running applications ({len(apps)}): {preview}{more}."
        }


class GetInstalledAppsTool(Tool):
    @property
    def name(self) -> str:
        return "get_installed_apps"

    @property
    def description(self) -> str:
        return "Lists installed applications detected on the device."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {"type": "object", "properties": {}, "required": []}

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.FILESYSTEM.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        ctx = agent.get_system_context()
        apps = ctx.applications.installed
        return {
            "success": True,
            "count": len(apps),
            "apps": apps,
            "message": f"Found {len(apps)} installed applications."
        }


class ActiveWindowTaskTool(Tool):
    """Executes tasks on the currently active window screen (App Store, Chrome, Finder, etc.)."""

    @property
    def name(self) -> str:
        return "active_window_task"

    @property
    def description(self) -> str:
        return "Executes tasks on whatever window screen is currently active (e.g. search in App Store, scroll, click, submit, copy, paste)."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {
                    "type": "string",
                    "description": "Task action: 'search', 'scroll_down', 'scroll_up', 'submit', 'escape', 'copy', 'paste', 'select_all', 'close_window', 'type'."
                },
                "query": {"type": "string", "description": "Search query or input text for the active window."},
                "app_name": {"type": "string", "description": "Optional specific application name, or empty for the active frontmost window."}
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "search")
        query = kwargs.get("query", "")
        app_name = kwargs.get("app_name", "")
        return agent.execute_tool("active_window_task", {
            "action": action,
            "query": query,
            "app_name": app_name
        })

