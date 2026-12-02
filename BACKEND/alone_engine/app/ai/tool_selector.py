"""
ALONE Tool Selector
===================
Selects appropriate tool primitives and constructs structured ToolCall payloads based on
intent, environment, capabilities, and safety requirements.
"""

from typing import Dict, Any, List
from app.ai.schemas import ToolCall, IntentType, RiskLevel
from app.utils.logger import get_logger

logger = get_logger("ai.tool_selector")


class ToolSelector:
    """Matches user intent with permissible tool invocations."""

    def __init__(self):
        pass

    def select_tool(self, intent: IntentType, parameters: Dict[str, Any], context: Dict[str, Any]) -> ToolCall:
        """Determines the appropriate tool call."""
        if intent == IntentType.OPEN_APPLICATION:
            app_name = parameters.get("app_name") or parameters.get("target") or "Google Chrome"
            return ToolCall(
                tool="OPEN_APPLICATION",
                arguments={"application": app_name},
                risk_level=RiskLevel.LOW
            )

        if intent == IntentType.SEARCH_WEB:
            query = parameters.get("query", "")
            return ToolCall(
                tool="SEARCH_WEB",
                arguments={"query": query},
                risk_level=RiskLevel.LOW
            )

        if intent == IntentType.SYSTEM_STATUS:
            return ToolCall(
                tool="GET_SYSTEM_INFO",
                arguments={},
                risk_level=RiskLevel.LOW
            )

        if intent == IntentType.UI_INTERACTION:
            return ToolCall(
                tool="UNIVERSAL_UI_ACTION",
                arguments=parameters,
                risk_level=RiskLevel.LOW
            )

        if intent in [IntentType.GITHUB_OPERATION, IntentType.GITHUB_CLOUD_AUTOMATION]:
            tool_name = parameters.get("tool") or "github_list_repositories"
            return ToolCall(
                tool=tool_name,
                arguments=parameters,
                risk_level=RiskLevel.LOW
            )

        # Default fallback tool
        return ToolCall(
            tool="EXECUTE_INTENT",
            arguments={"intent": intent.value, "params": parameters},
            risk_level=RiskLevel.LOW
        )


tool_selector = ToolSelector()
