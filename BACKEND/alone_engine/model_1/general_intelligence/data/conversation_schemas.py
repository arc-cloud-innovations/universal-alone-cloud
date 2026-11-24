"""ALONE Model 1 — General Intelligence Conversation Schemas.
Defines normalized data structures for dialogue, conversation history, and session state.
"""

from enum import Enum
from typing import List, Optional, Dict, Any
from pydantic import BaseModel, Field
import time
import uuid


class MessageRole(str, Enum):
    SYSTEM = "system"
    USER = "user"
    ASSISTANT = "assistant"


class Message(BaseModel):
    id: str = Field(default_factory=lambda: f"msg_{uuid.uuid4().hex[:8]}")
    role: MessageRole
    content: str
    timestamp: float = Field(default_factory=time.time)


class DialogueState(BaseModel):
    turn_count: int = 0
    last_intent: Optional[str] = None
    unresolved_entities: List[str] = Field(default_factory=list)
    current_topic: Optional[str] = None
    is_complete: bool = True
    missing_information: Optional[str] = None


class ConversationTurn(BaseModel):
    turn_id: str = Field(default_factory=lambda: f"turn_{uuid.uuid4().hex[:8]}")
    user_message: str
    assistant_response: str
    capability: str = "CONVERSATION"
    timestamp: float = Field(default_factory=time.time)
    metadata: Dict[str, Any] = Field(default_factory=dict)


class ConversationSession(BaseModel):
    conversation_id: str = Field(default_factory=lambda: f"conv_{uuid.uuid4().hex[:8]}")
    user_id: str = "anonymous_user"
    created_at: float = Field(default_factory=time.time)
    updated_at: float = Field(default_factory=time.time)
    turns: List[ConversationTurn] = Field(default_factory=list)
    state: DialogueState = Field(default_factory=DialogueState)

    def add_turn(self, user_msg: str, assistant_res: str, capability: str = "CONVERSATION", metadata: Optional[Dict[str, Any]] = None):
        turn = ConversationTurn(
            user_message=user_msg,
            assistant_response=assistant_res,
            capability=capability,
            metadata=metadata or {}
        )
        self.turns.append(turn)
        self.updated_at = time.time()
        self.state.turn_count = len(self.turns)

    def get_recent_history(self, max_turns: int = 5) -> List[ConversationTurn]:
        return self.turns[-max_turns:]

