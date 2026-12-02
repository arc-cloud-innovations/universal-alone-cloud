"""Dual-chat conversation synchronization keeping ALONE and Antigravity histories separate."""

import time
import uuid
from dataclasses import dataclass, field
from typing import Dict, List


@dataclass
class ConversationMessage:
    message_id: str
    conversation_id: str
    role: str
    content: str
    task_id: str
    created_at_ms: int = field(default_factory=lambda: int(time.time() * 1000))


class ConversationSyncManager:
    """Links ALONE Assistant conversations with Antigravity AgentChat without merging histories."""

    def __init__(self) -> None:
        self._alone_histories: Dict[str, List[ConversationMessage]] = {}
        self._agy_histories: Dict[str, List[ConversationMessage]] = {}
        self._links: Dict[str, str] = {}
        self._deliveries: set[str] = set()

    def link(self, alone_conv_id: str, agy_conv_id: str) -> None:
        self._links[alone_conv_id] = agy_conv_id

    def get_linked_antigravity_conv(self, alone_conv_id: str) -> str:
        if alone_conv_id not in self._links:
            self._links[alone_conv_id] = f"agy_conv_{uuid.uuid4().hex[:10]}"
        return self._links[alone_conv_id]

    def record_alone_message(self, alone_conv_id: str, role: str, content: str, task_id: str, delivery_key: str) -> bool:
        if delivery_key in self._deliveries:
            return False
        self._deliveries.add(delivery_key)
        self._alone_histories.setdefault(alone_conv_id, []).append(
            ConversationMessage(f"msg_{uuid.uuid4().hex[:10]}", alone_conv_id, role, content, task_id)
        )
        return True

    def record_antigravity_message(self, agy_conv_id: str, role: str, content: str, task_id: str, delivery_key: str) -> bool:
        if delivery_key in self._deliveries:
            return False
        self._deliveries.add(delivery_key)
        self._agy_histories.setdefault(agy_conv_id, []).append(
            ConversationMessage(f"agy_{uuid.uuid4().hex[:10]}", agy_conv_id, role, content, task_id)
        )
        return True

    def get_alone_history(self, alone_conv_id: str) -> List[ConversationMessage]:
        return list(self._alone_histories.get(alone_conv_id, []))

    def get_antigravity_history(self, agy_conv_id: str) -> List[ConversationMessage]:
        return list(self._agy_histories.get(agy_conv_id, []))
