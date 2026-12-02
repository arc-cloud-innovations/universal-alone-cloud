"""Universal Tool Abstraction for Stone 2.0 (Section 3).

Every tool in the system MUST implement the StoneTool contract.
No one-off tool calling implementations are permitted.
"""
from abc import ABC, abstractmethod
from typing import Dict, Any, Optional
from backend.stone.tools.result import ToolResult
from backend.stone.tools.schemas import ToolPermissionLevel, ActionImpact, ToolDefinition


class StoneTool(ABC):
    """Universal tool interface for Stone 2.0."""

    name: str
    description: str
    input_schema: Dict[str, Any]
    output_schema: Dict[str, Any]
    permission_level: ToolPermissionLevel = ToolPermissionLevel.READ_ONLY
    impact: ActionImpact = ActionImpact.SAFE
    requires_confirmation: bool = False

    def get_definition(self) -> ToolDefinition:
        return ToolDefinition(
            name=self.name,
            description=self.description,
            input_schema=self.input_schema,
            output_schema=self.output_schema,
            permission_level=self.permission_level,
            impact=self.impact,
            requires_confirmation=self.requires_confirmation
        )

    @abstractmethod
    async def execute(self, arguments: Dict[str, Any], context: Optional[Any] = None) -> ToolResult:
        """Executes the tool with validated arguments and returns a structured ToolResult."""
        pass
