from typing import Dict, List, Optional, Type, Any
from app.tools.base import Tool
from app.utils.logger import get_logger

logger = get_logger("tools.registry")


class ToolRegistry:
    """Central registry and discovery catalog for all ALONE tools."""

    def __init__(self):
        self._tools: Dict[str, Tool] = {}

    def register(self, tool: Tool) -> None:
        if tool.name in self._tools:
            logger.warning(f"Overwriting already registered tool: {tool.name}")
        self._tools[tool.name] = tool
        logger.debug(f"Registered tool: {tool.name}")

    def get_tool(self, name: str) -> Optional[Tool]:
        return self._tools.get(name)

    def list_tools(self) -> List[Tool]:
        return list(self._tools.values())

    def get_tools_schema(self) -> List[Dict[str, Any]]:
        """Returns tool definitions formatted for AI planners (e.g. OpenAI/Gemini function calling)."""
        schemas = []
        for tool in self._tools.values():
            schemas.append({
                "type": "function",
                "function": {
                    "name": tool.name,
                    "description": tool.description,
                    "parameters": tool.parameters,
                    "required_capabilities": tool.required_capabilities
                }
            })
        return schemas
