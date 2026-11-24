"""Stone 3.0 Conversation Memory Handler.

Section 4.1 & 4.2:
Manages persistent conversation turns and active short-term context.
"""

from __future__ import annotations
import uuid
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
from ..models import ConversationMessage
from ..repository import MemoryRepository


class ConversationMemoryHandler:
    """Handles conversation message persistence and short-term dialogue context."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def record_turn(
        self,
        conversation_id: str,
        user_id: str,
        role: str,
        content: str,
        metadata: Optional[Dict[str, Any]] = None,
    ) -> ConversationMessage:
        msg = ConversationMessage(
            message_id=f"msg_{uuid.uuid4().hex[:12]}",
            conversation_id=conversation_id,
            user_id=user_id,
            role=role,
            content=content,
            metadata=metadata or {},
            timestamp=datetime.now(timezone.utc),
        )
        self.repository.store_message(msg)
        return msg

    def get_recent_context(
        self, conversation_id: str, limit: int = 10
    ) -> List[ConversationMessage]:
        return self.repository.get_recent_messages(conversation_id, limit=limit)
