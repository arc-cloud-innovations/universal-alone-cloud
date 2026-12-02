"""Shared Memory Layer (Short-term, Long-term, Task, Conversation)."""
from typing import Dict, Any, List, Optional
import time

class ShortTermMemory:
    def __init__(self, max_items: int = 20):
        self.max_items = max_items
        self.buffer: List[Dict[str, Any]] = []

    def push(self, item: Dict[str, Any]):
        self.buffer.append({**item, "timestamp": time.time()})
        if len(self.buffer) > self.max_items:
            self.buffer.pop(0)

    def get_recent(self) -> List[Dict[str, Any]]:
        return list(self.buffer)

class ConversationMemory:
    def __init__(self):
        self.turns: List[Dict[str, str]] = []

    def record_turn(self, user: str, assistant: str, metadata: Optional[Dict[str, Any]] = None):
        self.turns.append({
            "user": user,
            "assistant": assistant,
            "timestamp": time.time(),
            "metadata": metadata or {}
        })

    def get_history(self, limit: int = 5) -> List[Dict[str, str]]:
        return self.turns[-limit:]

class TaskMemory:
    def __init__(self):
        self.tasks: Dict[str, Dict[str, Any]] = {}

    def save_task(self, task_id: str, data: Dict[str, Any]):
        self.tasks[task_id] = {**data, "updated_at": time.time()}

    def get_task(self, task_id: str) -> Optional[Dict[str, Any]]:
        return self.tasks.get(task_id)

class MemoryManager:
    def __init__(self):
        self.short_term = ShortTermMemory()
        self.conversation = ConversationMemory()
        self.task = TaskMemory()
