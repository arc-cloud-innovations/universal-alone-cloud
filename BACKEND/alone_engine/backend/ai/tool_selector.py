"""AI Brain Tool Selector for ALONE.

Routes tool selection, schema validation, and parameter extraction
through ModelRouter (e.g. mistral or llama3 locally, mistral-small in cloud).
"""
import logging
from typing import Any, Dict, List, Optional, Tuple
from backend.ai.router.routing_policy import TaskType
from backend.ai.router.model_router import ModelRouter

logger = logging.getLogger("alone.ai.tool_selector")


# Canonical Tool Catalog for ALONE Brain
TOOL_CATALOG: Dict[str, List[str]] = {
    "AppTools": [
        "open_application",
        "close_application",
        "list_applications",
        "search_application",
    ],
    "DeviceTools": [
        "set_wifi",
        "set_bluetooth",
        "set_flashlight",
        "set_volume",
        "set_brightness",
        "get_system_info",
    ],
    "ScreenTools": [
        "click_element",
        "type_text",
        "scroll_screen",
        "observe_screen",
    ],
    "AccessibilityTools": [
        "find_element_by_text",
        "perform_global_action",
    ],
    "MediaTools": [
        "media_play",
        "media_pause",
        "media_next",
        "media_previous",
    ],
    "WebTools": [
        "search_web",
        "open_url",
    ],
}


class BrainToolSelector:
    """Selects the best available tool for a user request via ModelRouter."""

    def __init__(self, router: Optional[ModelRouter] = None):
        self._router = router

    @property
    def router(self) -> ModelRouter:
        if self._router is None:
            from backend.ai.brain import AIBrain
            self._router = AIBrain.get_instance().router
        return self._router

    def decide_tool_requirement(self, intent_str: str, query: str) -> Tuple[bool, List[str]]:
        """Determine if a query genuinely requires tool invocation.
        
        Prevents unnecessary tool calls for conversational, reasoning, or knowledge queries.
        """
        lower = query.lower().strip()
        intent = intent_str.lower()

        # Pure knowledge, chat, or coding questions require NO tool
        if intent in ("conversation", "question", "coding", "writing", "research"):
            return False, []

        if intent == "application_control" or lower.startswith("open ") or lower.startswith("launch "):
            if "search" in lower and "open" in lower:
                return True, ["open_application", "observe_screen", "type_text"]
            return True, ["open_application"]

        if intent == "device_control":
            if "wifi" in lower:
                return True, ["set_wifi"]
            if "bluetooth" in lower:
                return True, ["set_bluetooth"]
            if "flashlight" in lower:
                return True, ["set_flashlight"]
            return True, ["get_system_info"]

        if intent == "screen_action" or "click" in lower or "tap" in lower:
            return True, ["click_element"]

        if intent == "web_search" or "search web" in lower or "google" in lower:
            return True, ["search_web"]

        if intent == "system_information" or "battery" in lower:
            return True, ["get_system_info"]

        if intent == "media_control":
            return True, ["media_play" if "play" in lower else "media_pause"]

        return False, []

    async def select_tool(
        self,
        command: str,
        available_tools: List[Dict[str, Any]],
        context: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Select a tool and produce validated invocation parameters."""
        prompt = (
            f"Given the user command: \"{command}\"\n"
            f"Available tool definitions: {available_tools}\n"
            f"Context: {context or {}}\n"
            f"Select the single best tool and formulate its JSON arguments."
        )

        response = await self.router.generate(
            prompt=prompt,
            task_type=TaskType.TOOL_SELECTION,
            system_prompt="You are ALONE's Tool Selector. Match instructions precisely to tool signatures.",
            temperature=0.1,
        )

        return {
            "command": command,
            "selection": response.content,
            "provider": response.provider_name,
            "model": response.model_name,
            "latency_ms": response.latency_ms,
        }


# Aliases for backward compatibility
ToolSelector = BrainToolSelector
