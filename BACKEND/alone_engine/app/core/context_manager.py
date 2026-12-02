"""
ALONE — Context Manager
Aggregates real-time session state, active application telemetry, screen context, and execution history.
"""

from typing import Dict, Any, List, Optional
from pydantic import BaseModel, Field
from app.ai.context_analyzer import ContextAnalyzer
from app.utils.logger import get_logger

logger = get_logger("core.context_manager")


class ContextSnapshot(BaseModel):
    device_id: str = "macbook-01"
    platform: str = "macOS"
    active_application: str = "Finder"
    active_window: str = "Desktop"
    screen_bounds: Dict[str, Any] = Field(default_factory=dict)
    active_task_id: Optional[str] = None
    recent_actions: List[Dict[str, Any]] = Field(default_factory=list)
    recent_tool_results: List[Dict[str, Any]] = Field(default_factory=list)
    metadata: Dict[str, Any] = Field(default_factory=dict)


class ContextManager:
    """Maintains situational awareness across the system, apps, and ongoing tasks."""

    _instance: Optional["ContextManager"] = None

    def __init__(self):
        self.analyzer = ContextAnalyzer()
        self.history_limit = 20
        self._action_history: List[Dict[str, Any]] = []
        self._tool_results: List[Dict[str, Any]] = []
        self._active_task_id: Optional[str] = None

    @classmethod
    def get_instance(cls) -> "ContextManager":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def set_active_task(self, task_id: Optional[str]):
        self._active_task_id = task_id

    def record_action(self, action_type: str, target: Optional[str], parameters: Dict[str, Any]):
        self._action_history.append({
            "type": action_type,
            "target": target,
            "parameters": parameters
        })
        if len(self._action_history) > self.history_limit:
            self._action_history.pop(0)

    def record_result(self, tool_name: str, success: bool, data: Optional[Dict[str, Any]] = None, error: Optional[str] = None):
        self._tool_results.append({
            "tool": tool_name,
            "success": success,
            "data": data or {},
            "error": error
        })
        if len(self._tool_results) > self.history_limit:
            self._tool_results.pop(0)

    def get_snapshot(self) -> ContextSnapshot:
        """Captures a live contextual snapshot of the system."""
        live_ctx = self.analyzer.get_active_context()
        return ContextSnapshot(
            device_id="macbook-01",
            platform="macOS",
            active_application=live_ctx.get("active_app", "Finder"),
            active_window=live_ctx.get("active_window", "Desktop"),
            screen_bounds=live_ctx.get("screen_bounds", {}),
            active_task_id=self._active_task_id,
            recent_actions=list(self._action_history),
            recent_tool_results=list(self._tool_results),
            metadata=live_ctx
        )
