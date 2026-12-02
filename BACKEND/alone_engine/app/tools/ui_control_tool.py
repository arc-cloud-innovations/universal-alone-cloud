"""
ALONE Dynamic UI Control Engine - Tool Wrapper
Registers the Dynamic UI Control Engine into the ALONE Tool Registry.
"""

from typing import Dict, Any, List
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability
from app.ui_control.controller import DynamicUIControlEngine


class DynamicUIControlTool(Tool):
    """Executes dynamic semantic UI control across macOS applications and web pages."""

    _engine_instance: DynamicUIControlEngine = None

    @classmethod
    def get_engine(cls) -> DynamicUIControlEngine:
        if cls._engine_instance is None:
            cls._engine_instance = DynamicUIControlEngine()
        return cls._engine_instance

    @property
    def name(self) -> str:
        return "dynamic_ui_control"

    @property
    def description(self) -> str:
        return (
            "Dynamically operates applications and websites (Chrome, YouTube, App Store, Finder) "
            "by observing UI elements, planning safe primitive actions (click, type, focus, scroll), "
            "and verifying the outcome without hardcoded app commands."
        )

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "command": {
                    "type": "string",
                    "description": "Natural language action to accomplish (e.g. 'Search YouTube for Python tutorials', 'open the first video', 'scroll down')."
                }
            },
            "required": ["command"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value, Capability.KEYBOARD.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        cmd = kwargs.get("command", "") or kwargs.get("query", "") or kwargs.get("input", "")
        if not cmd and kwargs:
            cmd = " ".join(str(v) for v in kwargs.values() if isinstance(v, str))
        if not cmd:
            return {"success": False, "message": "No command provided for Dynamic UI Control."}
        
        engine = self.get_engine()
        return engine.handle_request(cmd)
