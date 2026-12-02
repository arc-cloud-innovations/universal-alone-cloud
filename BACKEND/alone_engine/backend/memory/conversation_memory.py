"""
Conversation Memory Engine
==========================
Persists multi-turn conversations and produces rolling summaries of long chats.
"""

from typing import List, Dict, Any, Optional
import time
import uuid


class ConversationMemory:
    """Manages chat conversations and compaction summaries."""

    def __init__(self, conversation_id: Optional[str] = None):
        self.id = conversation_id or str(uuid.uuid4())
        self.title: str = "New Chat"
        self.created_at: float = time.time()
        self.updated_at: float = time.time()
        self.messages: List[Dict[str, Any]] = []
        self.summary: Optional[str] = None

    def add_message(self, role: str, content: str, metadata: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        msg = {
            "id": str(uuid.uuid4()),
            "role": role,
            "content": content,
            "timestamp": time.time(),
            "metadata": metadata or {}
        }
        self.messages.append(msg)
        self.updated_at = time.time()

        if self.title == "New Chat" and role == "user" and len(content.strip()) > 0:
            # Auto-generate title from first 6 words
            words = content.strip().split()
            self.title = " ".join(words[:6]).capitalize()

        return msg

    def get_messages(self, limit: Optional[int] = None) -> List[Dict[str, Any]]:
        if limit and len(self.messages) > limit:
            return self.messages[-limit:]
        return self.messages

    def should_compact(self, threshold_messages: int = 20) -> Boolean:
        return len(self.messages) >= threshold_messages

    def compact(self, keep_last: int = 6) -> str:
        """Summarizes older messages and keeps the most recent ones intact."""
        if len(self.messages) <= keep_last:
            return self.summary or ""

        older_msgs = self.messages[:-keep_last]
        condensed = []
        for m in older_msgs:
            role = m.get("role", "unknown")
            snippet = m.get("content", "")[:120].replace("\n", " ")
            condensed.append(f"{role.capitalize()}: {snippet}")

        new_summary = "Prior topic discussion: " + "; ".join(condensed[-8:])
        self.summary = new_summary
        return new_summary
