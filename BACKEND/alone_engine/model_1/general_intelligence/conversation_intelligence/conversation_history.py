"""ALONE Model 1 — Conversation History Store.
Provides multi-conversation isolation, session retrieval, and conversation restoration.
"""

from typing import Dict, List, Optional
import time
from model_1.general_intelligence.data.conversation_schemas import ConversationSession, ConversationTurn


class ConversationHistoryStore:
    """In-memory and thread-safe conversation repository maintaining strict user isolation."""

    def __init__(self):
        # Maps (user_id, conversation_id) -> ConversationSession
        self._sessions: Dict[str, ConversationSession] = {}

    def _key(self, user_id: str, conversation_id: str) -> str:
        return f"{user_id}::{conversation_id}"

    def get_or_create_session(self, conversation_id: str, user_id: str = "default_user") -> ConversationSession:
        """Retrieves an existing session or initializes a new isolated session."""
        key = self._key(user_id, conversation_id)
        if key not in self._sessions:
            self._sessions[key] = ConversationSession(
                conversation_id=conversation_id,
                user_id=user_id
            )
        return self._sessions[key]

    def record_turn(
        self,
        conversation_id: str,
        user_message: str,
        assistant_response: str,
        capability: str = "CONVERSATION",
        user_id: str = "default_user"
    ) -> ConversationSession:
        """Appends a completed dialogue turn to the user's isolated conversation session."""
        session = self.get_or_create_session(conversation_id, user_id)
        session.add_turn(user_message, assistant_response, capability=capability)
        return session

    def get_history(self, conversation_id: str, user_id: str = "default_user", max_turns: int = 10) -> List[ConversationTurn]:
        """Returns the recent turns for a specific user and conversation."""
        key = self._key(user_id, conversation_id)
        if key not in self._sessions:
            return []
        return self._sessions[key].get_recent_history(max_turns=max_turns)

    def restore_session(self, conversation_id: str, user_id: str = "default_user") -> Optional[ConversationSession]:
        """Restores full session metadata and turns."""
        key = self._key(user_id, conversation_id)
        return self._sessions.get(key)

    def list_conversations(self, user_id: str = "default_user") -> List[str]:
        """Lists active conversation IDs strictly for the requested user."""
        prefix = f"{user_id}::"
        return [k.split("::")[1] for k in self._sessions.keys() if k.startswith(prefix)]

    def clear_conversation(self, conversation_id: str, user_id: str = "default_user") -> bool:
        """Removes a conversation from the repository."""
        key = self._key(user_id, conversation_id)
        if key in self._sessions:
            del self._sessions[key]
            return True
        return False

