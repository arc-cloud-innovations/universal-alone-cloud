"""
ALONE Memory Manager
====================
Master memory orchestrator uniting ConversationMemory, TaskMemory, DeviceMemory, and Preferences.
"""

from typing import List, Dict, Any, Optional
from app.memory.conversation_memory import ConversationMemory
from app.memory.task_memory import TaskMemory
from app.memory.device_memory import DeviceMemory
from app.memory.preferences import PreferencesManager
from app.health.health_monitor import health_monitor
from app.utils.logger import get_logger

logger = get_logger("memory.manager")


class MemoryManager:
    """Stores conversational memory turns, past tasks, device profiles, and preferences."""

    _instance: Optional["MemoryManager"] = None

    def __init__(self, max_history_turns: int = 50, db: Optional[Any] = None):
        self.db = db
        self.conversation = ConversationMemory(max_turns=max_history_turns)

        self.tasks = TaskMemory()
        self.devices = DeviceMemory()
        self.preferences = PreferencesManager()
        self._cache: Dict[str, Any] = {}
        health_monitor.report_status("memory", True, "Memory subsystem operational")

    @classmethod
    def get_instance(cls) -> "MemoryManager":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def add_interaction(self, user_text: str, assistant_response: str, app_context: Optional[str] = None):
        """Adds a turn to conversational memory."""
        self.conversation.append("user", user_text, app_context=app_context)
        self.conversation.append("assistant", assistant_response, app_context=app_context)

    def record_interaction(self, role: str, content: str, app_context: Optional[str] = None, tool_used: Optional[str] = None):
        """Appends a single turn to conversation memory."""
        self.conversation.append(role, content, app_context=app_context)

    def get_conversation_history(self, limit: int = 10) -> List[Dict[str, Any]]:
        """Returns recent conversation history for prompt contexts."""
        return self.get_recent_history(limit)

    def get_recent_history(self, limit: int = 10) -> List[Dict[str, Any]]:
        turns = self.conversation.get_recent(limit)
        return [
            {
                "timestamp": t.timestamp,
                "user": t.content if t.role == "user" else "",
                "assistant": t.content if t.role == "assistant" else "",
                "app_context": t.app_context
            }
            for t in turns
        ]

    def clear(self):
        self.conversation.clear()
        self._cache.clear()


# Global singleton instance for backward compatibility
memory_manager = MemoryManager.get_instance()
