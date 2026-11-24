from typing import Dict, Any, List
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability


class MarkedFrameControlTool(Tool):
    """Controls marked frames, cards, and tools on the active window screen."""

    @property
    def name(self) -> str:
        return "marked_frame_control"

    @property
    def description(self) -> str:
        return (
            "Checks each marked frame/card/tool on the active window screen (App Store, Safari, Finder, etc.), "
            "matches user target queries with typo tolerance (e.g. 'use Truf cads' -> 'Truf Cards'), "
            "and clicks or opens that frame or its action button (Get/Open)."
        )

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "target": {
                    "type": "string",
                    "description": "The name, title, or index of the marked frame/card to click (e.g. 'Truf cads', 'Truf Cards', 'Balatro', 'Arcade', 'frame 5')."
                },
                "action": {
                    "type": "string",
                    "description": "The action to perform: 'click', 'open', 'get', 'use', 'install', 'download'."
                },
                "app_name": {
                    "type": "string",
                    "description": "Optional application process name (e.g. 'App Store', 'Google Chrome')."
                }
            },
            "required": ["target"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        target = kwargs.get("target", "")
        action = kwargs.get("action", "click")
        app_name = kwargs.get("app_name", "")
        return agent.execute_tool("marked_frame_control", {
            "target": target,
            "action": action,
            "app_name": app_name
        })


class MarkScreenToolsTool(Tool):
    """Scans and numbers interactive tools, cards, and frames on the active window screen."""

    @property
    def name(self) -> str:
        return "mark_screen_tools"

    @property
    def description(self) -> str:
        return (
            "Scans the active window screen, detects all interactive tools, sidebar buttons, and content cards, "
            "numbers them with red bounding frames, and returns the list of marked frames."
        )

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "app_name": {
                    "type": "string",
                    "description": "Optional target application name."
                }
            },
            "required": []
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        app_name = kwargs.get("app_name", "")
        return agent.execute_tool("mark_screen_tools", {
            "app_name": app_name
        })
