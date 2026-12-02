"""
ALONE — Conversation Memory
Tracks conversational turns, context threads, and dialogue semantics.
"""

import time
from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field


class DialogueTurn(BaseModel):
    timestamp: float = Field(default_factory=time.time)
    role: str  # "user", "assistant", "system"
    content: str
    intent: Optional[str] = None
    app_context: Optional[str] = None


class ConversationMemory:
    """Maintains sliding dialogue history for conversational context."""

    def __init__(self, max_turns: int = 50):
        self.max_turns = max_turns
        self._turns: List[DialogueTurn] = []

    def append(self, role: str, content: str, intent: Optional[str] = None, app_context: Optional[str] = None):
        self._turns.append(DialogueTurn(
            role=role,
            content=content,
            intent=intent,
            app_context=app_context
        ))
        if len(self._turns) > self.max_turns:
            self._turns.pop(0)

    def get_recent(self, limit: int = 10) -> List[DialogueTurn]:
        return self._turns[-limit:]

    def format_history_for_prompt(self, limit: int = 6) -> str:
        recent = self.get_recent(limit)
        return "\n".join([f"{t.role.capitalize()}: {t.content}" for t in recent])

    def clear(self):
        self._turns.clear()
