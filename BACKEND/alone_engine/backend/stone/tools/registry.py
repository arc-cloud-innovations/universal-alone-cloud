"""Tool Registry for Stone 2.0 (Sections 4, 5, 32).

Central catalog of all available tools in Stone 2.0.
Guarantees:
- Models can only select tools registered here (never invent new ones).
- Strict argument validation against schemas.
- Clean capability listing for context matching.
"""
from typing import Dict, Any, Optional, List, Tuple
from backend.stone.tools.base import StoneTool
from backend.stone.tools.validator import ToolValidator
from backend.stone.tools.schemas import ToolDefinition
from backend.stone.tools.builtin import (
    CalculatorTool,
    CurrentTimeTool,
    WebSearchTool,
    WebFetchTool,
    DeepResearchTool,
    FileReadTool,
    FileListTool,
    AndroidOpenAppTool,
    AndroidGetBatteryTool,
    AndroidGetDeviceInfoTool,
    AndroidGetWifiStateTool,
    AndroidSetFlashlightTool,
    AndroidSearchTool,
    AndroidCaptureScreenTool,
    AndroidTapTool,
    AndroidInputTextTool,
    AndroidInspectScreenTool,
)


class StoneToolRegistry:
    """Master tool registry for Stone 2.0."""

    def __init__(self, register_builtins: bool = True):
        self._tools: Dict[str, StoneTool] = {}
        if register_builtins:
            self._register_builtins()

    def _register_builtins(self) -> None:
        """Registers the standard suite of production Stone 2.0 tools."""
        self.register(CalculatorTool())
        self.register(CurrentTimeTool())
        self.register(WebSearchTool())
        self.register(WebFetchTool())
        self.register(DeepResearchTool())
        self.register(FileReadTool())
        self.register(FileListTool())
        self.register(AndroidOpenAppTool())
        self.register(AndroidGetBatteryTool())
        self.register(AndroidGetDeviceInfoTool())
        self.register(AndroidGetWifiStateTool())
        self.register(AndroidSetFlashlightTool())
        self.register(AndroidSearchTool())
        self.register(AndroidCaptureScreenTool())
        self.register(AndroidTapTool())
        self.register(AndroidInputTextTool())
        self.register(AndroidInspectScreenTool())

    def register(self, tool: StoneTool) -> None:
        """Registers a tool implementing the StoneTool abstraction."""
        if not isinstance(tool, StoneTool):
            raise TypeError(f"Tool {tool} must inherit from StoneTool")
        self._tools[tool.name] = tool

    def unregister(self, name: str) -> None:
        """Removes a tool from registry."""
        self._tools.pop(name, None)

    def get(self, name: str) -> Optional[StoneTool]:
        """Retrieves a registered tool by its unique name."""
        return self._tools.get(name)

    def list_tools(self) -> List[StoneTool]:
        """Lists all registered tool instances."""
        return list(self._tools.values())

    def list_available(self, context: Optional[Any] = None) -> List[Dict[str, Any]]:
        """Returns concise definitions and input schemas for LLM tool selection."""
        available = []
        for tool in self._tools.values():
            available.append({
                "name": tool.name,
                "description": tool.description,
                "input_schema": tool.input_schema,
                "impact": tool.impact.value if hasattr(tool.impact, "value") else str(tool.impact),
                "requires_confirmation": tool.requires_confirmation
            })
        return available

    def validate(self, name: str, arguments: Dict[str, Any]) -> Tuple[bool, Optional[Dict[str, Any]], Optional[str]]:
        """Validates tool existence and argument schema."""
        tool = self.get(name)
        if not tool:
            return False, None, f"Tool '{name}' is not registered in StoneToolRegistry"

        return ToolValidator.validate(tool.input_schema, arguments, allow_repair=True)


# Default singleton instance
default_registry = StoneToolRegistry()
