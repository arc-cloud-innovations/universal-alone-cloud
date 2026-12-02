"""
ALONE — Tool Registry
Centralized registration of operational primitives, capability mappings, risk grading, and confirmation criteria.
"""

from typing import Dict, List, Optional, Callable, Any
from pydantic import BaseModel, Field
from app.ai.schemas import ActionType, RiskLevel
from app.utils.logger import get_logger

logger = get_logger("core.tool_registry")


class ToolDefinition(BaseModel):
    name: str
    description: str
    action_type: ActionType
    required_capability: str
    risk_level: RiskLevel = RiskLevel.LOW
    requires_confirmation: bool = False
    parameters_schema: Dict[str, Any] = Field(default_factory=dict)


class ToolRegistry:
    """Registry maintaining all available ALONE operational primitives and execution handlers."""

    _instance: Optional["ToolRegistry"] = None

    def __init__(self):
        self._tools: Dict[str, ToolDefinition] = {}
        self._handlers: Dict[str, Callable] = {}
        self._register_default_primitives()

    @classmethod
    def get_instance(cls) -> "ToolRegistry":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def _register_default_primitives(self):
        """Registers the standard ALONE universal tool definitions."""
        defs = [
            ToolDefinition(
                name="OPEN_APPLICATION",
                description="Launches or brings to foreground an installed application.",
                action_type=ActionType.OPEN_APPLICATION,
                required_capability="application_control",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                parameters_schema={"application": "str"}
            ),
            ToolDefinition(
                name="CLOSE_APPLICATION",
                description="Closes or terminates a running application.",
                action_type=ActionType.CLOSE_APPLICATION,
                required_capability="application_control",
                risk_level=RiskLevel.MEDIUM,
                requires_confirmation=False,
                parameters_schema={"application": "str"}
            ),
            ToolDefinition(
                name="OPEN_URL",
                description="Opens a URL in the user's default browser or active tab.",
                action_type=ActionType.OPEN_URL,
                required_capability="browser_control",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                parameters_schema={"url": "str"}
            ),
            ToolDefinition(
                name="OBSERVE",
                description="Captures accessibility hierarchy and screen state of active application.",
                action_type=ActionType.OBSERVE,
                required_capability="screen_observation",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False
            ),
            ToolDefinition(
                name="FIND",
                description="Locates a semantic UI element by role, name, or text.",
                action_type=ActionType.FIND,
                required_capability="ui_automation",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                parameters_schema={"target": "str"}
            ),
            ToolDefinition(
                name="CLICK",
                description="Clicks on a located UI element or target.",
                action_type=ActionType.CLICK,
                required_capability="mouse",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                parameters_schema={"target": "str"}
            ),
            ToolDefinition(
                name="TYPE",
                description="Types text into the currently focused text field.",
                action_type=ActionType.TYPE,
                required_capability="keyboard",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                parameters_schema={"text": "str"}
            ),
            ToolDefinition(
                name="KEYPRESS",
                description="Sends a keyboard key combination or shortcut.",
                action_type=ActionType.KEYPRESS,
                required_capability="keyboard",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                parameters_schema={"key": "str", "modifiers": "list"}
            ),
            ToolDefinition(
                name="GET_BATTERY",
                description="Retrieves current battery percentage and charging status.",
                action_type=ActionType.GET_BATTERY,
                required_capability="system_information",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False
            ),
            ToolDefinition(
                name="GET_NETWORK_STATUS",
                description="Checks Wi-Fi and network connectivity status.",
                action_type=ActionType.GET_NETWORK_STATUS,
                required_capability="system_information",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False
            ),
            ToolDefinition(
                name="TAKE_SCREENSHOT",
                description="Captures a full screenshot of the primary display.",
                action_type=ActionType.TAKE_SCREENSHOT,
                required_capability="screen_observation",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False
            ),
            ToolDefinition(
                name="SET_VOLUME",
                description="Sets the system audio output volume level.",
                action_type=ActionType.SET_VOLUME,
                required_capability="media_control",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                parameters_schema={"level": "int"}
            ),
            ToolDefinition(
                name="DELETE_FILE",
                description="Deletes a file or directory permanently.",
                action_type=ActionType.DELETE_FILE,
                required_capability="filesystem",
                risk_level=RiskLevel.HIGH,
                requires_confirmation=True,
                parameters_schema={"path": "str"}
            ),
            ToolDefinition(
                name="LOCK_DEVICE",
                description="Locks the user screen session immediately.",
                action_type=ActionType.LOCK_DEVICE,
                required_capability="system_information",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False
            ),
            ToolDefinition(
                name="CREATE_FOLDER",
                description="Creates a new directory at the specified filesystem location.",
                action_type=ActionType.CREATE_FOLDER,
                required_capability="filesystem",
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                parameters_schema={"path": "str"}
            )
        ]

        for d in defs:
            self._tools[d.name] = d

    def register_tool(self, tool: ToolDefinition, handler: Optional[Callable] = None):
        self._tools[tool.name] = tool
        if handler:
            self._handlers[tool.name] = handler
        logger.info(f"Registered tool: {tool.name} (Risk: {tool.risk_level.value})")

    def get_tool(self, name: str) -> Optional[ToolDefinition]:
        return self._tools.get(name)

    def list_tools(self) -> List[ToolDefinition]:
        return list(self._tools.values())

    def get_tools_schema(self) -> List[Dict[str, Any]]:
        return [
            {
                "name": t.name,
                "description": t.description,
                "parameters": t.parameters_schema,
                "risk": t.risk_level.value,
                "requires_confirmation": t.requires_confirmation
            }
            for t in self._tools.values()
        ]
