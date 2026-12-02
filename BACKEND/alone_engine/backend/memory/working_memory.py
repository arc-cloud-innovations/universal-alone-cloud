"""
Working Memory Engine
=====================
Tracks active entities, pronouns, task state, and multi-turn references.
"""

from typing import Dict, Any, Optional, List
import time


class WorkingMemory:
    """In-memory active state buffer for the current dialogue turn."""

    def __init__(self):
        self.active_topic: Optional[str] = None
        self.entities: Dict[str, Any] = {}
        self.last_user_query: Optional[str] = None
        self.last_assistant_response: Optional[str] = None
        self.last_action: Optional[str] = None
        self.last_tool_result: Optional[Any] = None
        self.recent_pronouns: Dict[str, str] = {}
        self.updated_at: float = time.time()

    def update_turn(self, user_text: str, assistant_text: str, action: Optional[str] = None, result: Optional[Any] = None):
        self.last_user_query = user_text
        self.last_assistant_response = assistant_text
        if action:
            self.last_action = action
        if result:
            self.last_tool_result = result
        self.updated_at = time.time()

    def set_entity(self, key: str, value: Any):
        self.entities[key] = value

    def get_entity(self, key: str) -> Optional[Any]:
        return self.entities.get(key)

    def clear(self):
        self.active_topic = None
        self.entities.clear()
        self.last_user_query = None
        self.last_assistant_response = None
        self.last_action = None
        self.last_tool_result = None
        self.recent_pronouns.clear()
