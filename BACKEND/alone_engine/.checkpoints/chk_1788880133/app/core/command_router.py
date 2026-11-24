from typing import Dict, Any, Optional
from app.ai.planner import Planner, Plan
from app.system.system_context import SystemContext
from app.tools.registry import ToolRegistry
from app.utils.logger import get_logger

logger = get_logger("core.command_router")


class CommandRouter:
    """Routes natural language queries to matching tools via the AI planner."""

    def __init__(self, planner: Planner, tool_registry: ToolRegistry):
        self.planner = planner
        self.tool_registry = tool_registry

    def route(self, user_command: str, system_context: SystemContext, context_summary: str = "") -> Plan:
        """Determines the appropriate tool execution plan for the incoming natural command."""
        logger.info(f"Routing user command: '{user_command}'")
        plan = self.planner.create_plan(
            user_input=user_command,
            system_context=system_context,
            context_str=context_summary
        )

        if plan.has_action():
            tool = self.tool_registry.get_tool(plan.tool_name)
            if not tool:
                logger.warning(f"Plan requested unknown tool '{plan.tool_name}'")
                return Plan(tool_name=None, parameters={}, reasoning=f"Tool '{plan.tool_name}' is not registered.")
        
        return plan
